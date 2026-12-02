package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.RiskAssessment;
import com.abc.icbtc.repository.RiskAssessmentRepository;
import com.abc.icbtc.service.ApplicationInventoryService;
import com.abc.icbtc.web.dto.ApplicationSummary;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Risk "why/impact" reasoning and decision support (gaps E and G).
 * <ul>
 *   <li>Narrative: why the application has its risk level and what the
 *       business impact would be (LLM when configured, otherwise a
 *       rule-generated narrative from the scored factors and the cross-domain
 *       dependency model).</li>
 *   <li>Alternatives: every modernization strategy with explicit trade-offs and
 *       an effort range (P10 / P50 / P90 months) whose width grows with the risk
 *       score, so uncertainty is quantified rather than hidden.</li>
 * </ul>
 */
@Service
public class RiskInsightService {

    public static final String RULE_SET = "risk-insight-rules@v1";

    private final RiskAssessmentRepository risks;
    private final ApplicationInventoryService inventory;
    private final AiReasoner reasoner;
    private final ObjectMapper objectMapper;

    public RiskInsightService(RiskAssessmentRepository risks, ApplicationInventoryService inventory,
                              AiReasoner reasoner, ObjectMapper objectMapper) {
        this.risks = risks;
        this.inventory = inventory;
        this.reasoner = reasoner;
        this.objectMapper = objectMapper;
    }

    public record Narrative(String why, String impact, List<String> watchItems) {
    }

    public record Alternative(String strategy, boolean recommended, String benefit, String tradeOff,
                              String riskNote, double effortP10Months, double effortP50Months,
                              double effortP90Months) {
    }

    public record Insight(String application, String domain, Integer riskScore, String riskLevel,
                          List<String> factors, List<String> mitigations,
                          List<RequirementAnalysisService.CrossDomainImpact> downstream, Narrative narrative,
                          List<Alternative> alternatives, String uncertaintyNote, AiReasoner.Provenance provenance) {
    }

    public Insight insight(String applicationName) {
        ApplicationSummary app = inventory.listApplications().stream()
                .filter(a -> a.name().equalsIgnoreCase(applicationName)).findFirst()
                .orElseThrow(() -> new NoSuchElementException("Unknown application: " + applicationName));
        RiskAssessment latest = risks.findByApplicationName(app.name(),
                PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "id"))).stream().findFirst().orElse(null);
        int score = latest == null ? baselineScore(app.riskLevel()) : latest.getScore();
        String level = latest == null ? app.riskLevel() : latest.getLevel();
        List<String> factors = latest == null ? List.of("Inventory risk level " + app.riskLevel()
                + " (no agent assessment yet)") : readList(latest.getFactorsJson());
        List<String> mitigations = latest == null ? List.of() : readList(latest.getMitigationsJson());
        var downstream = RequirementAnalysisService.DEPENDENCIES.stream()
                .filter(d -> d.fromDomain().equals(app.domain())).toList();

        Narrative narrative;
        AiReasoner.Provenance provenance;
        var ai = reasoner.reason("risk-narrative", "v1", Map.of(
                "application", app.name(), "domain", app.domain(), "score", String.valueOf(score), "level", level,
                "factors", String.join("; ", factors), "mitigations", String.join("; ", mitigations),
                "dependencies", downstream.stream().map(d -> d.toDomain() + ": " + d.impact())
                        .collect(Collectors.joining("; "))), Narrative.class);
        if (ai.isPresent() && ai.get().value().why() != null) {
            narrative = ai.get().value();
            provenance = ai.get().provenance();
        } else {
            narrative = ruleNarrative(app, score, level, factors, mitigations, downstream);
            provenance = AiReasoner.Provenance.rules(RULE_SET);
        }
        return new Insight(app.name(), app.domain(), score, level, factors, mitigations, downstream, narrative,
                alternatives(app, score),
                "Effort ranges are P10/P50/P90 estimates from a heuristic model; the spread widens with the risk "
                        + "score. They are illustrative and must be validated by delivery teams.", provenance);
    }

    static Narrative ruleNarrative(ApplicationSummary app, int score, String level, List<String> factors,
                                   List<String> mitigations,
                                   List<RequirementAnalysisService.CrossDomainImpact> downstream) {
        String why = app.name() + " is rated " + level + " (score " + score + ") mainly because: "
                + (factors.isEmpty() ? "no specific factors were recorded" : String.join("; ", factors)) + ".";
        String impact = downstream.isEmpty()
                ? "A failed change would mainly affect " + app.domain() + " operations."
                : "A failed change would ripple into " + downstream.stream()
                        .map(RequirementAnalysisService.CrossDomainImpact::toDomain).distinct()
                        .collect(Collectors.joining(", ")) + ": " + downstream.get(0).impact();
        List<String> watch = new ArrayList<>();
        if (mitigations.isEmpty()) {
            watch.add("No mitigations recorded yet - run the Risk Assessment agent.");
        } else {
            mitigations.stream().limit(3).forEach(m -> watch.add("Track mitigation: " + m));
        }
        if (score >= 70) {
            watch.add("HIGH risk: two approvers required and a dual-run reconciliation before cut-over.");
        }
        return new Narrative(why, impact, watch);
    }

    /** Strategy baselines: effort (months, P50 at medium risk), benefit, trade-off. */
    private static final List<Object[]> STRATEGIES = List.of(
            new Object[]{"REHOST", 3.0, "Fastest exit from legacy hardware; low change risk.",
                    "Keeps COBOL logic and batch windows; little business agility gained."},
            new Object[]{"REPLATFORM", 5.0, "Moves to managed runtime/database with modest change.",
                    "Technical debt in the code remains; some re-testing of batch timing."},
            new Object[]{"REFACTOR", 9.0, "Modular, testable services; enables real-time APIs.",
                    "Needs strong regression tests and business-rule extraction; medium delivery risk."},
            new Object[]{"RE_ARCHITECT", 14.0, "Event-driven, cloud-native target; best long-term agility.",
                    "Largest effort and coexistence period; needs dual-run reconciliation."},
            new Object[]{"REPLACE", 11.0, "Buy a package; vendor carries the roadmap.",
                    "Customisation limits, data migration and vendor lock-in; licence cost."});

    static List<Alternative> alternatives(ApplicationSummary app, int score) {
        double riskFactor = 0.7 + score / 100.0 * 0.8;          // 0.7 .. 1.5
        double spread = 0.25 + score / 100.0 * 0.45;            // 25% .. 70%
        List<Alternative> out = new ArrayList<>();
        for (Object[] s : STRATEGIES) {
            String strategy = (String) s[0];
            double p50 = round((Double) s[1] * riskFactor);
            String riskNote = switch (strategy) {
                case "REHOST", "REPLATFORM" -> score >= 70 ? "Low delivery risk, but leaves the high business risk "
                        + "unaddressed." : "Low delivery risk.";
                case "RE_ARCHITECT" -> "Highest delivery risk; justified when the domain needs real-time change.";
                default -> "Medium delivery risk.";
            };
            out.add(new Alternative(strategy, strategy.equalsIgnoreCase(app.modernizationStrategy()),
                    (String) s[2], (String) s[3], riskNote, round(p50 * (1 - spread * 0.6)), p50,
                    round(p50 * (1 + spread))));
        }
        return out;
    }

    private static String describe(Object o) {
        if (o instanceof Map<?, ?> m) {
            Object d = m.get("description");
            if (d == null) {
                d = m.get("factor");
            }
            if (d == null) {
                d = m.get("name");
            }
            return String.valueOf(d == null ? m : d);
        }
        return String.valueOf(o);
    }

    private static int baselineScore(String level) {
        return switch (level == null ? "" : level.toUpperCase()) {
            case "HIGH" -> 75;
            case "LOW" -> 25;
            default -> 50;
        };
    }

    private static double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Object> raw = objectMapper.readValue(json, new TypeReference<List<Object>>() { });
            return raw.stream().map(RiskInsightService::describe).toList();
        } catch (Exception ex) {
            return List.of(json);
        }
    }
}
