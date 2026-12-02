package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.RiskAssessment;
import com.abc.icbtc.domain.TestCase;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.RiskAssessmentRepository;
import com.abc.icbtc.repository.TestCaseRepository;
import com.abc.icbtc.service.AuditService;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Test generation from a requirement + mappings + risks, with coverage-gap
 * analysis (gaps A1, A9, F). Previously test cases came only from templates.
 *
 * <p>Each requirement clause gets an id (C1, C2, ...). The LLM (when
 * configured) or the rule engine proposes tests that reference clause ids;
 * the coverage analysis then reports clauses with no test. Generated tests are
 * persisted as PENDING TestCase rows and go through the existing TEST_CASE
 * human approval workflow, labelled with their provenance.
 */
@Service
public class TestGenerationService {

    public static final String PROMPT = "test-generation";
    public static final String PROMPT_VERSION = "v1";
    public static final String RULE_SET = "test-generation-rules@v1";

    private final AiReasoner reasoner;
    private final TestCaseRepository testCases;
    private final MigrationMappingRepository mappings;
    private final RiskAssessmentRepository risks;
    private final AuditService auditService;

    public TestGenerationService(AiReasoner reasoner, TestCaseRepository testCases,
                                 MigrationMappingRepository mappings, RiskAssessmentRepository risks,
                                 AuditService auditService) {
        this.reasoner = reasoner;
        this.testCases = testCases;
        this.mappings = mappings;
        this.risks = risks;
        this.auditService = auditService;
    }

    public record GeneratedTest(String name, String category, String clauseRef, String steps,
                                String expectedResult, Long testCaseId) {
    }

    public record Clause(String id, String text, boolean covered) {
    }

    public record Generation(String application, List<Clause> clauses, List<GeneratedTest> tests,
                             List<String> uncoveredClauses, double coveragePct,
                             AiReasoner.Provenance provenance) {
    }

    public record LlmTests(List<LlmTest> tests) {
    }

    public record LlmTest(String name, String category, String clauseRef, String steps, String expectedResult) {
    }

    @Transactional
    public Generation generate(String requirementRef, String requirementText, String application,
                               boolean persist, String username) {
        if (requirementText == null || requirementText.isBlank()) {
            throw new IllegalArgumentException("Requirement text is required");
        }
        List<String> clauseTexts = RequirementAnalysisService.clauses(requirementText);
        if (clauseTexts.isEmpty()) {
            clauseTexts = List.of(requirementText.trim());
        }
        String app = application == null || application.isBlank() ? "Unassigned" : application;
        List<MigrationMapping> appMappings = "Unassigned".equals(app) ? List.of()
                : mappings.findByApplicationName(app, Pageable.ofSize(8)).getContent();
        List<RiskAssessment> appRisks = "Unassigned".equals(app) ? List.of()
                : risks.findByApplicationName(app, Pageable.ofSize(1)).getContent();

        StringBuilder numbered = new StringBuilder();
        for (int i = 0; i < clauseTexts.size(); i++) {
            numbered.append("C").append(i + 1).append(": ").append(clauseTexts.get(i)).append("\n");
        }
        List<GeneratedTest> tests = new ArrayList<>();
        AiReasoner.Provenance provenance;
        var ai = reasoner.reason(PROMPT, PROMPT_VERSION, Map.of(
                "clauses", numbered.toString(),
                "application", app,
                "mappings", appMappings.stream().map(m -> m.getSourceField() + " -> " + m.getTargetEntity() + "."
                        + m.getTargetField() + " (" + m.getTransformation() + ")").collect(Collectors.joining("; ")),
                "risks", appRisks.stream().map(r -> r.getLevel() + " (score " + r.getScore() + "): "
                        + r.getFactorsJson()).collect(Collectors.joining("; "))), LlmTests.class);
        if (ai.isPresent() && ai.get().value().tests() != null && !ai.get().value().tests().isEmpty()) {
            provenance = ai.get().provenance();
            for (LlmTest t : ai.get().value().tests()) {
                if (t.name() == null || t.steps() == null) {
                    continue;
                }
                tests.add(new GeneratedTest(t.name(), category(t.category()), t.clauseRef(), t.steps(),
                        t.expectedResult(), null));
            }
        } else {
            provenance = AiReasoner.Provenance.rules(RULE_SET);
            tests.addAll(ruleTests(clauseTexts, appMappings, appRisks));
        }

        Set<String> coveredIds = tests.stream().map(GeneratedTest::clauseRef)
                .filter(java.util.Objects::nonNull)
                .flatMap(ref -> Pattern.compile("C\\d+").matcher(ref).results().map(java.util.regex.MatchResult::group))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<Clause> clauses = new ArrayList<>();
        List<String> uncovered = new ArrayList<>();
        for (int i = 0; i < clauseTexts.size(); i++) {
            String id = "C" + (i + 1);
            boolean covered = coveredIds.contains(id);
            clauses.add(new Clause(id, clauseTexts.get(i), covered));
            if (!covered) {
                uncovered.add(id + ": " + clauseTexts.get(i));
            }
        }
        double coverage = Math.round((clauseTexts.size() - uncovered.size()) * 1000.0 / clauseTexts.size()) / 10.0;

        if (persist) {
            List<GeneratedTest> saved = new ArrayList<>();
            for (GeneratedTest t : tests) {
                TestCase tc = new TestCase(app, truncate(t.name(), 200), TestCase.TestCategory.valueOf(t.category()),
                        t.steps(), t.expectedResult(), null, null, null,
                        truncate((requirementRef == null ? "REQ" : requirementRef) + " " + t.clauseRef(), 60),
                        provenance.label());
                tc.setCoverageNote(provenance.label());
                saved.add(new GeneratedTest(t.name(), t.category(), t.clauseRef(), t.steps(), t.expectedResult(),
                        testCases.save(tc).getId()));
            }
            tests = saved;
            auditService.record(username, "TESTS_GENERATED", tests.size() + " test(s) generated for " + app
                    + " (" + requirementRef + ") - " + provenance.label());
        }
        return new Generation(app, clauses, tests, uncovered, coverage, provenance);
    }

    List<GeneratedTest> ruleTests(List<String> clauses, List<MigrationMapping> appMappings,
                                  List<RiskAssessment> appRisks) {
        List<GeneratedTest> out = new ArrayList<>();
        Pattern number = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(%|percent|days?|hours?|minutes?|usd|eur|gbp|\\$)?",
                Pattern.CASE_INSENSITIVE);
        for (int i = 0; i < clauses.size(); i++) {
            String id = "C" + (i + 1);
            String clause = clauses.get(i);
            String lower = clause.toLowerCase(Locale.ROOT);
            out.add(new GeneratedTest("Verify " + id + ": " + shorten(clause), "FUNCTIONAL", id,
                    "1. Set up data that satisfies the clause's preconditions.\n2. Perform the operation described: \""
                            + clause + "\"\n3. Inspect the result and the audit log.",
                    "The system behaves exactly as stated in " + id + " and the action is audited.", null));
            if (lower.matches(".*\\b(if|when|unless|only|must not|cannot|never|exceed|above|below|more than|less than)\\b.*")) {
                out.add(new GeneratedTest("Reject the non-conforming case for " + id, "NEGATIVE", id,
                        "1. Set up data that violates the clause's condition.\n2. Attempt the operation.",
                        "The operation is rejected or handled as specified, with a clear error and no partial "
                                + "posting.", null));
            }
            Matcher m = number.matcher(clause);
            if (m.find()) {
                String value = m.group(1);
                String unit = m.group(2) == null ? "" : m.group(2);
                out.add(new GeneratedTest("Boundary values around " + value + unit + " for " + id, "BOUNDARY", id,
                        "Execute the operation at just below, exactly at, and just above " + value + unit + ".",
                        "Below/at/above the limit produce the outcomes defined in " + id
                                + "; no rounding drift at the boundary.", null));
            }
            if (lower.matches(".*\\b(notif|email|sms|alert|inform)\\w*.*")) {
                out.add(new GeneratedTest("Customer notification for " + id, "FUNCTIONAL", id,
                        "Trigger the event in " + id + " and check the notification service output.",
                        "Exactly one notification is sent to the right customer within the stated time.", null));
            }
        }
        for (MigrationMapping mm : appMappings.stream().limit(3).toList()) {
            out.add(new GeneratedTest("Migrated value check " + mm.getSourceField() + " -> " + mm.getTargetEntity()
                    + "." + mm.getTargetField(), "DATA_MIGRATION", "C1",
                    "Run the dry-run migration and compare source and target for this field ("
                            + mm.getTransformation() + ").",
                    "Every migrated value equals the transformed source value; rejects are quarantined, not dropped.",
                    null));
        }
        for (RiskAssessment r : appRisks) {
            if ("HIGH".equalsIgnoreCase(r.getLevel()) || "CRITICAL".equalsIgnoreCase(r.getLevel())) {
                out.add(new GeneratedTest("Regression pack for high-risk " + r.getApplicationName(), "REGRESSION",
                        "C1", "Re-run the existing regression suite for " + r.getApplicationName()
                        + " after the change.", "No previously passing test fails.", null));
            }
        }
        return out;
    }

    private static String category(String raw) {
        if (raw == null) {
            return "FUNCTIONAL";
        }
        String c = raw.trim().toUpperCase(Locale.ROOT);
        try {
            TestCase.TestCategory.valueOf(c);
            return c;
        } catch (IllegalArgumentException ex) {
            return "FUNCTIONAL";
        }
    }

    private static String shorten(String s) {
        return s.length() > 90 ? s.substring(0, 87) + "..." : s;
    }

    private static String truncate(String s, int n) {
        return s == null ? null : s.length() > n ? s.substring(0, n) : s;
    }
}
