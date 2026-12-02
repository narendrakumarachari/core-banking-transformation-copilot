package com.abc.icbtc.service;

import com.abc.icbtc.domain.MigrationMapping;
import com.abc.icbtc.domain.MigrationTemplate;
import com.abc.icbtc.repository.MigrationMappingRepository;
import com.abc.icbtc.repository.MigrationTemplateRepository;
import com.abc.icbtc.web.dto.GenerateTemplateRequest;
import com.abc.icbtc.web.dto.MigrationTemplateResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Migration code templates. Templates are
 * generated from the application's migration mappings: approved mappings
 * when any exist, otherwise all mappings with {@code usedApprovedOnly}
 * false so the caller can see the templates rest on unapproved input.
 * Every generated artifact carries the header
 * "Generated template — review before use; not a validated migration."
 * Templates are never applied automatically — a human must review them
 * before any real migration runs.
 */
@Service
public class MigrationTemplateService {

    public static final String HEADER =
            "Generated template — review before use; not a validated migration.";

    private static final java.util.Map<String, String> ENTITY_TABLES = java.util.Map.of(
            "Customer", "customers",
            "Account", "accounts",
            "Transaction", "transactions",
            "Loan", "loans");

    private final MigrationMappingRepository mappings;
    private final MigrationTemplateRepository templates;
    private final ObjectMapper objectMapper;

    public MigrationTemplateService(MigrationMappingRepository mappings,
                                    MigrationTemplateRepository templates,
                                    ObjectMapper objectMapper) {
        this.mappings = mappings;
        this.templates = templates;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public MigrationTemplateResponse generate(GenerateTemplateRequest request, String generatedBy) {
        String app = request.applicationName().trim();
        List<MigrationMapping> approved = mappings
                .findByStatusAndApplicationName(MigrationMapping.MappingStatus.APPROVED, app,
                        Pageable.unpaged()).getContent();
        boolean usedApprovedOnly = !approved.isEmpty();
        List<MigrationMapping> used = usedApprovedOnly ? approved
                : mappings.findByApplicationName(app, Pageable.unpaged()).getContent();
        if (used.isEmpty()) {
            throw new NoSuchElementException("No migration mappings found for application: " + app);
        }

        String className = toClassName(app) + "FieldMapper";
        String sqlTemplate = buildSql(app, used);
        String javaClass = buildJava(className, app, used);
        List<String> validationRules = buildValidationRules(used);
        String reconciliationReport = buildReconciliationReport(app, used, usedApprovedOnly);

        MigrationTemplate saved = templates.save(new MigrationTemplate(
                app, used.size(), usedApprovedOnly, sqlTemplate, javaClass,
                toJson(validationRules), reconciliationReport, generatedBy));
        return toResponse(saved);
    }

    public MigrationTemplateResponse latest(String applicationName) {
        return templates.findFirstByApplicationNameOrderByGeneratedAtDescIdDesc(applicationName.trim())
                .map(this::toResponse)
                .orElseThrow(() -> new NoSuchElementException(
                        "No migration templates found for application: " + applicationName));
    }

    private String buildSql(String app, List<MigrationMapping> used) {
        StringBuilder sql = new StringBuilder();
        sql.append("-- ").append(HEADER).append('\n');
        sql.append("-- Migration template for ").append(app)
                .append(" (").append(used.size()).append(" mappings).\n");
        sql.append("-- DO NOT run against production data without human review.\n\n");
        // One INSERT...SELECT per target entity, in first-seen order.
        List<String> entities = new ArrayList<>();
        for (MigrationMapping m : used) {
            if (!entities.contains(m.getTargetEntity())) {
                entities.add(m.getTargetEntity());
            }
        }
        for (String entity : entities) {
            List<MigrationMapping> forEntity = used.stream()
                    .filter(m -> m.getTargetEntity().equals(entity)).toList();
            String table = ENTITY_TABLES.getOrDefault(entity, entity.toLowerCase(Locale.ROOT) + "s");
            String legacyTable = "legacy_" + app.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
            sql.append("INSERT INTO ").append(table).append(" (");
            sql.append(String.join(", ", forEntity.stream()
                    .map(MigrationMapping::getTargetField).toList()));
            sql.append(")\nSELECT\n");
            List<String> selects = new ArrayList<>();
            for (MigrationMapping m : forEntity) {
                selects.add("    " + selectExpression(m));
            }
            sql.append(String.join(",\n", selects));
            sql.append("\nFROM ").append(legacyTable).append(";\n\n");
        }
        return sql.toString().trim() + "\n";
    }

    /** Per-mapping SELECT expression for the SQL template. */
    private String selectExpression(MigrationMapping m) {
        String source = m.getSourceField();
        String transformation = m.getTransformation() == null ? "" : m.getTransformation();
        String kind = transformation.split(":", 2)[0].trim().toUpperCase(Locale.ROOT);
        return switch (kind) {
            case "DIRECT_COPY" -> source + " AS " + m.getTargetField();
            case "TYPE_CONVERSION" -> {
                if (transformation.toLowerCase(Locale.ROOT).contains("divide by 100")) {
                    yield "/* legacy amount is integer cents */ " + source + " / 100 AS "
                            + m.getTargetField();
                }
                if (transformation.toLowerCase(Locale.ROOT).contains("yyyymmdd")) {
                    yield "/* legacy date YYYYMMDD becomes an ISO date */ TO_DATE("
                            + source + ", 'YYYYMMDD') AS " + m.getTargetField();
                }
                yield "/* " + transformation + " */ CAST(" + source + " AS " + targetSqlType(m)
                        + ") AS " + m.getTargetField();
            }
            case "LOOKUP" -> "/* " + transformation + " */ " + source + " AS " + m.getTargetField();
            default -> source + " AS " + m.getTargetField() + " -- " + transformation;
        };
    }

    private String targetSqlType(MigrationMapping m) {
        return switch (m.getTargetField()) {
            case "balance", "amount", "principalAmount" -> "DECIMAL(19, 2)";
            default -> "VARCHAR";
        };
    }

    private String buildJava(String className, String app, List<MigrationMapping> used) {
        StringBuilder java = new StringBuilder();
        java.append("// ").append(HEADER).append('\n');
        java.append("// Migration mapping class for ").append(app)
                .append(" — generated from ").append(used.size())
                .append(" migration mappings. Review before use.\n\n");
        java.append("import java.math.BigDecimal;\n");
        java.append("import java.util.HashMap;\n");
        java.append("import java.util.Map;\n\n");
        java.append("public class ").append(className).append(" {\n\n");
        java.append("    /** Maps one legacy row to target fields. */\n");
        java.append("    public Map<String, Object> map(Map<String, Object> legacyRow) {\n");
        java.append("        Map<String, Object> target = new HashMap<>();\n");
        for (MigrationMapping m : used) {
            java.append("        // ").append(m.getSourceField()).append(" -> ")
                    .append(m.getTargetEntity()).append('.').append(m.getTargetField())
                    .append(" (").append(m.getTransformation()).append(")\n");
            java.append("        target.put(\"").append(m.getTargetField()).append("\", ")
                    .append(javaExpression(m)).append(");\n");
        }
        java.append("        return target;\n");
        java.append("    }\n");
        java.append("}\n");
        return java.toString();
    }

    /** Per-mapping Java expression for the generated mapper. */
    private String javaExpression(MigrationMapping m) {
        String source = "legacyRow.get(\"" + m.getSourceField() + "\")";
        String transformation = m.getTransformation() == null ? "" : m.getTransformation();
        String kind = transformation.split(":", 2)[0].trim().toUpperCase(Locale.ROOT);
        // NOTE: no trailing line comments on the expressions below — the
        // transformation is already documented in the comment line above
        // each put, and a trailing "// ..." would comment out the ");".
        return switch (kind) {
            case "TYPE_CONVERSION" -> {
                if (transformation.toLowerCase(Locale.ROOT).contains("divide by 100")) {
                    yield "new BigDecimal(String.valueOf(" + source + ")).divide(new BigDecimal(\"100\"))";
                }
                yield source;
            }
            default -> source;
        };
    }

    private List<String> buildValidationRules(List<MigrationMapping> used) {
        List<String> rules = new ArrayList<>();
        rules.add(HEADER);
        for (MigrationMapping m : used) {
            rules.add(m.getTargetField() + " must not be null (mapped from " + m.getSourceField() + ")");
            if (List.of("balance", "amount", "principalAmount").contains(m.getTargetField())) {
                rules.add(m.getTargetField() + " must be >= 0");
            }
            if (m.getTransformation() != null
                    && m.getTransformation().toUpperCase(Locale.ROOT).startsWith("LOOKUP")) {
                rules.add(m.getTargetField()
                        + ": values not found in the lookup table must be quarantined for manual review");
            }
        }
        return rules;
    }

    private String buildReconciliationReport(String app, List<MigrationMapping> used,
                                             boolean usedApprovedOnly) {
        StringBuilder report = new StringBuilder();
        report.append(HEADER).append('\n');
        report.append("Reconciliation report for ").append(app).append('\n');
        report.append("Mappings applied: ").append(used.size())
                .append(usedApprovedOnly ? " (approved mappings only)" : " (all mappings — none approved)")
                .append('\n');
        report.append("Target entities: ");
        report.append(String.join(", ", used.stream().map(MigrationMapping::getTargetEntity)
                .distinct().toList())).append('\n');
        report.append("Checks to run after applying the template:\n");
        report.append("- Source rows in the legacy extract vs mapped rows in each target table "
                + "(counts must match; every unmapped row is listed as an exception).\n");
        report.append("- Null checks: no target row may have a null value for a mapped mandatory field.\n");
        report.append("- Balance checks: the sum of mapped balances must equal the legacy control total.\n");
        report.append("- Lookup checks: every LOOKUP value must resolve; unresolved values are quarantined.\n");
        report.append("Source row counts are not recorded by this generator — count the legacy extract "
                + "before applying the template and record the totals here.\n");
        return report.toString();
    }

    private String toClassName(String app) {
        StringBuilder name = new StringBuilder();
        for (String part : app.split("[^A-Za-z0-9]+")) {
            if (!part.isEmpty()) {
                name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return name.isEmpty() ? "Migration" : name.toString();
    }

    private MigrationTemplateResponse toResponse(MigrationTemplate t) {
        return new MigrationTemplateResponse(
                t.getId(), t.getApplicationName(), t.getMappingCount(), t.isUsedApprovedOnly(),
                t.getSqlTemplate(), t.getJavaMappingClass(),
                fromJson(t.getValidationRulesJson()), t.getReconciliationReport(), t.getGeneratedAt());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise migration template", ex);
        }
    }

    private List<String> fromJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not read stored migration template", ex);
        }
    }
}
