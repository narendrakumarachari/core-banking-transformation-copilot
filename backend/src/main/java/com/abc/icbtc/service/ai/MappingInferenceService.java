package com.abc.icbtc.service.ai;

import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.service.AuditService;
import com.abc.icbtc.service.ai.BankingLexicon.TargetField;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mapping inference for an <em>unseen</em> legacy schema (gaps A1, C). The
 * existing schema compare relies on a demo synonym map; this service proposes
 * mappings for any legacy table:
 * <ol>
 *   <li>the LLM (when configured) proposes source -> target mappings, or the
 *       rule engine does, by expanding legacy abbreviations
 *       ({@link BankingLexicon#ABBREVIATIONS}) and scoring word overlap with
 *       the target model;</li>
 *   <li>every proposal is then validated deterministically before it can reach
 *       approval: the target field must exist, the types must be compatible,
 *       and the transformation is executed on the sample value; NOT NULL
 *       coverage reports required target fields nothing maps to.</li>
 * </ol>
 * Persisted proposals become MigrationMapping rows (AI_SUGGESTED status = "awaiting
 * review") with {@code generatedBy} set honestly, and go through the existing
 * human approval workflow.
 */
@Service
public class MappingInferenceService {

    public static final String PROMPT = "mapping-inference";
    public static final String PROMPT_VERSION = "v1";
    public static final String RULE_SET = "mapping-inference-rules@v1";

    private final AiReasoner reasoner;
    private final MigrationMappingRepository mappings;
    private final AuditService auditService;

    public MappingInferenceService(AiReasoner reasoner, MigrationMappingRepository mappings,
                                   AuditService auditService) {
        this.reasoner = reasoner;
        this.mappings = mappings;
        this.auditService = auditService;
    }

    public record SourceField(String name, String type, boolean nullable, String sample) {
    }

    public record Checks(boolean targetExists, boolean typeCompatible, boolean sampleTransformOk,
                         String sampleOutput, String note) {
        public boolean passed() {
            return targetExists && typeCompatible && sampleTransformOk;
        }
    }

    public record Proposal(String sourceField, String targetEntity, String targetField, String transformation,
                           String rule, double confidence, String rationale, Checks checks,
                           String generatedBy) {
    }

    public record Inference(String table, List<Proposal> proposals, List<String> unmappedSourceFields,
                            List<String> uncoveredRequiredTargets, int passed, int failed,
                            AiReasoner.Provenance provenance, List<Long> persistedMappingIds) {
    }

    public record LlmMappings(List<LlmMapping> mappings) {
    }

    public record LlmMapping(String sourceField, String targetEntity, String targetField, String transformation,
                             String rule, Double confidence, String rationale) {
    }

    @Transactional
    public Inference infer(String table, List<SourceField> fields, String applicationName, boolean persist,
                           String username) {
        if (fields == null || fields.isEmpty()) {
            throw new IllegalArgumentException("At least one legacy field is required");
        }
        if (fields.size() > 200) {
            throw new IllegalArgumentException("At most 200 legacy fields per request");
        }
        List<Proposal> proposals;
        AiReasoner.Provenance provenance;
        var ai = reasoner.reason(PROMPT, PROMPT_VERSION, Map.of(
                "table", table == null ? "LEGACY" : table,
                "fields", fields.stream().map(f -> f.name() + " : " + f.type() + " : "
                        + (f.nullable() ? "nullable" : "not null") + " : " + (f.sample() == null ? "" : f.sample()))
                        .collect(Collectors.joining("\n")),
                "target", BankingLexicon.TARGET_SCHEMA.stream()
                        .map(t -> t.entity() + "." + t.field() + " : " + t.type() + " : "
                                + (t.required() ? "required" : "optional"))
                        .collect(Collectors.joining("\n"))), LlmMappings.class);
        if (ai.isPresent() && ai.get().value().mappings() != null && !ai.get().value().mappings().isEmpty()) {
            provenance = ai.get().provenance();
            proposals = new ArrayList<>();
            for (LlmMapping m : ai.get().value().mappings()) {
                SourceField src = fields.stream().filter(f -> f.name().equalsIgnoreCase(m.sourceField()))
                        .findFirst().orElse(null);
                if (src == null || m.targetField() == null) {
                    continue;
                }
                proposals.add(validate(src, m.targetEntity(), m.targetField(),
                        m.transformation() == null ? "DIRECT_COPY" : m.transformation(), m.rule(),
                        m.confidence() == null ? 0.5 : m.confidence(), m.rationale(), "LLM"));
            }
        } else {
            provenance = AiReasoner.Provenance.rules(RULE_SET);
            proposals = ruleProposals(fields);
        }
        Set<String> mappedSources = proposals.stream().map(Proposal::sourceField).collect(Collectors.toSet());
        List<String> unmapped = fields.stream().map(SourceField::name).filter(n -> !mappedSources.contains(n))
                .toList();
        Set<String> touchedEntities = proposals.stream().filter(p -> p.checks().targetExists())
                .map(Proposal::targetEntity).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> covered = proposals.stream().filter(p -> p.checks().passed())
                .map(p -> p.targetEntity() + "." + p.targetField()).collect(Collectors.toSet());
        List<String> uncovered = BankingLexicon.TARGET_SCHEMA.stream()
                .filter(t -> t.required() && touchedEntities.contains(t.entity()))
                .map(t -> t.entity() + "." + t.field())
                .filter(k -> !covered.contains(k))
                .toList();
        int passed = (int) proposals.stream().filter(p -> p.checks().passed()).count();
        List<Long> ids = new ArrayList<>();
        if (persist) {
            String app = applicationName == null || applicationName.isBlank() ? "Unassigned" : applicationName;
            for (Proposal p : proposals) {
                if (!p.checks().targetExists()) {
                    continue;
                }
                MigrationMapping mm = new MigrationMapping(app, (table == null ? "" : table + ".") + p.sourceField(),
                        p.targetEntity(), p.targetField(), p.transformation(),
                        BigDecimal.valueOf(p.confidence()).setScale(2, RoundingMode.HALF_UP));
                mm.setGeneratedBy(p.generatedBy());
                mm.setAiExplanation(("LLM".equals(p.generatedBy()) ? "AI-inferred mapping (" + provenance.model()
                        + ", " + provenance.version() + "): " : "Rule-inferred mapping (" + RULE_SET + "): ")
                        + p.rationale() + (p.rule() == null ? "" : " Rule: " + p.rule() + ".")
                        + " Checks: " + (p.checks().passed() ? "passed" : "FAILED - " + p.checks().note()));
                ids.add(mappings.save(mm).getId());
            }
            auditService.record(username, "MAPPINGS_INFERRED", ids.size() + " mapping(s) inferred for "
                    + app + " from " + table + " - " + provenance.label());
        }
        return new Inference(table, proposals, unmapped, uncovered, passed, proposals.size() - passed,
                provenance, ids);
    }

    // ---------------------------------------------------------------- rules

    List<Proposal> ruleProposals(List<SourceField> fields) {
        List<Proposal> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        String dominantEntity = dominantEntity(fields);
        for (SourceField f : fields) {
            List<String> words = BankingLexicon.fieldWords(f.name());
            TargetField best = null;
            double bestScore = 0;
            for (TargetField t : BankingLexicon.TARGET_SCHEMA) {
                double score = score(words, t, dominantEntity);
                if (score > bestScore && !used.contains(t.entity() + "." + t.field())) {
                    bestScore = score;
                    best = t;
                }
            }
            if (best == null || bestScore < 0.5) {
                continue;
            }
            used.add(best.entity() + "." + best.field());
            String[] tr = transformation(f, best);
            double confidence = Math.min(0.95, Math.round(bestScore * 100.0) / 100.0);
            out.add(validate(f, best.entity(), best.field(), tr[0], tr[1], confidence,
                    "Legacy name '" + f.name() + "' expands to '" + String.join(" ", words) + "', matching "
                            + best.entity() + "." + best.field() + ".", "RULE_ENGINE"));
        }
        return out;
    }

    private static String dominantEntity(List<SourceField> fields) {
        Map<String, Long> counts = fields.stream().flatMap(f -> BankingLexicon.fieldWords(f.name()).stream())
                .filter(w -> Set.of("customer", "account", "transaction", "loan").contains(w))
                .collect(Collectors.groupingBy(w -> w, Collectors.counting()));
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    private static double score(List<String> sourceWords, TargetField t, String dominantEntity) {
        List<String> targetWords = BankingLexicon.fieldWords(t.field());
        String entity = t.entity().toLowerCase(Locale.ROOT);
        Set<String> src = new LinkedHashSet<>(sourceWords);
        boolean entityNamed = src.remove(entity);
        if (src.isEmpty()) {
            return 0;
        }
        // Words like "number"/"date" alone are weak; require the content word to match.
        Set<String> tgt = new LinkedHashSet<>(targetWords);
        tgt.remove(entity);
        if (tgt.isEmpty()) {
            tgt.addAll(targetWords);
        }
        long hits = src.stream().filter(w -> tgt.contains(w)
                || tgt.stream().anyMatch(x -> x.startsWith(w) || w.startsWith(x) && w.length() > 3)).count();
        String joinedSrc = String.join("", src);
        String joinedTgt = String.join("", tgt);
        double s = joinedSrc.equals(joinedTgt) ? 1.0 : (double) hits / Math.max(src.size(), tgt.size());
        if (entityNamed || entity.equals(dominantEntity)) {
            s += 0.15;
        } else if (dominantEntity != null && !targetWords.contains(dominantEntity)) {
            s -= 0.2;
        }
        return Math.max(0, Math.min(1.0, s));
    }

    private static String[] transformation(SourceField f, TargetField t) {
        String type = f.type() == null ? "" : f.type().toUpperCase(Locale.ROOT);
        String sample = f.sample() == null ? "" : f.sample().trim();
        boolean integerish = type.matches(".*(INT|NUMBER\\(\\d+\\)|NUMERIC\\(\\d+\\)|PIC S?9+(\\(\\d+\\))?$|COMP).*")
                && !type.contains(",") && !type.contains("V");
        if ("DECIMAL".equals(t.type()) && integerish && !t.field().toLowerCase(Locale.ROOT).contains("rate")) {
            return new String[]{"TYPE_CONVERSION", "integer cents / 100"};
        }
        if (("DATE".equals(t.type()) || "TIMESTAMP".equals(t.type())) && sample.matches("\\d{8}")) {
            return new String[]{"TYPE_CONVERSION", "YYYYMMDD -> ISO date"};
        }
        if ("ENUM".equals(t.type())) {
            return new String[]{"LOOKUP", "legacy code -> target enum (A/D/C -> ACTIVE/DORMANT/CLOSED for status)"};
        }
        return new String[]{"DIRECT_COPY", null};
    }

    // ----------------------------------------------------------- validation

    Proposal validate(SourceField src, String entity, String field, String transformation, String rule,
                      double confidence, String rationale, String generatedBy) {
        Optional<TargetField> target = BankingLexicon.TARGET_SCHEMA.stream()
                .filter(t -> t.entity().equalsIgnoreCase(String.valueOf(entity)) && t.field().equalsIgnoreCase(field))
                .findFirst();
        if (target.isEmpty()) {
            return new Proposal(src.name(), entity, field, transformation, rule, confidence, rationale,
                    new Checks(false, false, false, null, "Target field does not exist in the data model"),
                    generatedBy);
        }
        TargetField t = target.get();
        boolean compatible = compatible(src.type(), t.type(), transformation);
        String sampleOut = null;
        boolean sampleOk = true;
        String note = compatible ? "" : "Source type " + src.type() + " is not compatible with " + t.type() + ". ";
        if (src.sample() != null && !src.sample().isBlank()) {
            try {
                sampleOut = apply(src.sample().trim(), t.type(), transformation, rule);
            } catch (RuntimeException ex) {
                sampleOk = false;
                note += "Sample '" + src.sample() + "' failed the " + transformation + " transform. ";
            }
        }
        if (t.required() && src.nullable()) {
            note += "Target is NOT NULL but the source is nullable: null rows must be quarantined. ";
        }
        return new Proposal(src.name(), t.entity(), t.field(), transformation, rule, confidence, rationale,
                new Checks(true, compatible, sampleOk, sampleOut, note.trim()), generatedBy);
    }

    private static boolean compatible(String sourceType, String targetType, String transformation) {
        String s = sourceType == null ? "" : sourceType.toUpperCase(Locale.ROOT);
        boolean numeric = s.matches(".*(INT|NUM|DEC|PIC S?9|COMP|NUMBER|FLOAT|DOUBLE|MONEY).*");
        boolean text = s.matches(".*(CHAR|TEXT|STRING|PIC X|VARCHAR).*");
        boolean date = s.matches(".*(DATE|TIME).*");
        return switch (targetType) {
            case "DECIMAL", "INTEGER" -> numeric || (text && "TYPE_CONVERSION".equals(transformation));
            case "DATE", "TIMESTAMP" -> date || text || numeric;
            case "ENUM" -> text || "LOOKUP".equals(transformation);
            default -> true;
        };
    }

    static String apply(String sample, String targetType, String transformation, String rule) {
        String r = rule == null ? "" : rule.toLowerCase(Locale.ROOT);
        switch (targetType) {
            case "DECIMAL":
                BigDecimal v = new BigDecimal(sample.replace(",", ""));
                if ("TYPE_CONVERSION".equals(transformation) && (r.contains("cent") || r.contains("/ 100"))) {
                    v = v.movePointLeft(2);
                }
                return v.toPlainString();
            case "INTEGER":
                return String.valueOf(Integer.parseInt(sample));
            case "DATE":
            case "TIMESTAMP":
                if (sample.matches("\\d{8}")) {
                    return LocalDate.parse(sample, DateTimeFormatter.BASIC_ISO_DATE).toString();
                }
                return LocalDate.parse(sample.substring(0, Math.min(10, sample.length()))).toString();
            case "ENUM":
                if (sample.length() > 1 && !sample.matches("[A-Z_]+")) {
                    throw new IllegalArgumentException("Not an enum code");
                }
                return Map.of("A", "ACTIVE", "D", "DORMANT", "C", "CLOSED").getOrDefault(sample, sample);
            default:
                return sample;
        }
    }
}
