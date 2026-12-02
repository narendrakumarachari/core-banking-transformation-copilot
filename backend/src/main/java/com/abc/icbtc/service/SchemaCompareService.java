package com.abc.icbtc.service;

import com.abc.icbtc.domain.SchemaComparison;
import com.abc.icbtc.repository.SchemaComparisonRepository;
import com.abc.icbtc.web.dto.CompareSchemasRequest;
import com.abc.icbtc.web.dto.FieldComparisonDto;
import com.abc.icbtc.web.dto.IncompatibleTypeDto;
import com.abc.icbtc.web.dto.SchemaComparisonResponse;
import com.abc.icbtc.web.dto.SchemaDto;
import com.abc.icbtc.web.dto.SchemaFieldDto;
import com.abc.icbtc.web.dto.SchemaTableDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Schema parsing and comparison.
 *
 * <h2>Matching rules (deterministic, in priority order)</h2>
 * <ol>
 *   <li>Normalised names equal (lower-cased, non-alphanumerics stripped) and
 *       base types equal → {@code EXACT}.</li>
 *   <li>Normalised names equal but base types differ → {@code TYPE_MISMATCH}.</li>
 *   <li>Names linked by the demo synonym map (below) or by a legacy
 *       {@code CUST_}/{@code ACCT_}/{@code TXN_}/{@code LOAN_} prefix whose
 *       remainder the modern name ends with → {@code RENAMED}.</li>
 *   <li>Otherwise the legacy field is {@code MISSING_IN_MODERN} and the
 *       unmatched modern field is {@code MISSING_IN_LEGACY}.</li>
 * </ol>
 * Base type means the type name before any size, e.g. {@code VARCHAR(255)}
 * → {@code VARCHAR}; a length shrink is reported as a data-quality issue,
 * not a mismatch. {@code mandatoryFieldsMissing} are NOT NULL legacy fields
 * with no modern counterpart. {@code duplicateCandidates} are modern fields
 * claimed by more than one legacy field.
 *
 * <h2>Demo synonym map</h2>
 * The seeded demo pair maps the legacy customer/account flat file to the
 * modern domain: CUST_NO→customerId, CUST_NAME→customerName,
 * ACCT_NO→accountNumber, BAL_AMT→ledgerBalance, ACCT_TYPE→accountType,
 * CUST_DOB→dateOfBirth.
 */
@Service
public class SchemaCompareService {

    /** Legacy field (normalised) → modern field (normalised). */
    static final Map<String, String> SYNONYMS = Map.of(
            "custno", "customerid",
            "custname", "customername",
            "acctno", "accountnumber",
            "balamt", "ledgerbalance",
            "accttype", "accounttype",
            "custdob", "dateofbirth");

    private static final List<String> LEGACY_PREFIXES = List.of("cust_", "acct_", "txn_", "loan_");

    private static final Pattern CREATE_TABLE = Pattern.compile(
            "(?is)CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?[\"`\\[]?([A-Za-z0-9_]+)[\"`\\]]?\\s*\\(");
    private static final Pattern TABLE_BODY_SPLIT = Pattern.compile(",(?![^()]*\\))");

    private final SchemaComparisonRepository comparisons;
    private final ObjectMapper objectMapper;

    public SchemaCompareService(SchemaComparisonRepository comparisons, ObjectMapper objectMapper) {
        this.comparisons = comparisons;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- parse

    /** Parses an uploaded.sql DDL or.json schema file. */
    public SchemaDto parse(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "schema" : file.getOriginalFilename();
        String lower = filename.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".json")) {
                return objectMapper.readValue(file.getInputStream(), SchemaDto.class);
            }
            if (lower.endsWith(".sql")) {
                String sql = new String(file.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                return parseSql(filename.replaceAll("(?i)\\.sql$", ""), sql);
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read schema file: " + filename, ex);
        }
        throw new IllegalArgumentException(
                "Unsupported schema file type: " + filename + " (expected .sql or .json)");
    }

    /**
     * Parses {@code CREATE TABLE name (col TYPE [NOT NULL], ...)} statements.
     * Table/column constraint lines (PRIMARY KEY, FOREIGN KEY, UNIQUE, CHECK,
     * CONSTRAINT) are skipped. Types are normalised to upper case.
     */
    static SchemaDto parseSql(String name, String sql) {
        List<SchemaTableDto> tables = new ArrayList<>();
        Matcher matcher = CREATE_TABLE.matcher(sql);
        while (matcher.find()) {
            String tableName = matcher.group(1);
            // The body runs to the parenthesis matching the opening one
            // (types such as VARCHAR(255) nest parentheses inside it).
            int depth = 1;
            int i = matcher.end();
            while (i < sql.length() && depth > 0) {
                char ch = sql.charAt(i);
                if (ch == '(') {
                    depth++;
                } else if (ch == ')') {
                    depth--;
                }
                i++;
            }
            if (depth != 0) {
                throw new IllegalArgumentException(
                        "Unbalanced parentheses in CREATE TABLE " + tableName);
            }
            String body = sql.substring(matcher.end(), i - 1);
            List<SchemaFieldDto> fields = new ArrayList<>();
            for (String part : TABLE_BODY_SPLIT.split(body)) {
                String def = part.trim();
                if (def.isEmpty() || isConstraint(def)) {
                    continue;
                }
                String[] tokens = def.split("\\s+");
                if (tokens.length < 2) {
                    continue;
                }
                String fieldName = tokens[0].replaceAll("[\"`\\[\\]]", "");
                String type = normaliseType(tokens[1]);
                boolean nullable = !def.toUpperCase(Locale.ROOT).contains("NOT NULL")
                        && !def.toUpperCase(Locale.ROOT).contains("PRIMARY KEY");
                fields.add(new SchemaFieldDto(fieldName, type, nullable));
            }
            tables.add(new SchemaTableDto(tableName, fields));
        }
        if (tables.isEmpty()) {
            throw new IllegalArgumentException("No CREATE TABLE statements found in SQL schema");
        }
        return new SchemaDto(name, tables);
    }

    private static boolean isConstraint(String def) {
        String upper = def.toUpperCase(Locale.ROOT);
        return upper.startsWith("PRIMARY KEY") || upper.startsWith("FOREIGN KEY")
                || upper.startsWith("UNIQUE") || upper.startsWith("CHECK")
                || upper.startsWith("CONSTRAINT") || upper.startsWith("KEY ")
                || upper.startsWith("INDEX ");
    }

    static String normaliseType(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    /** Base type: the type name before any "(size)" suffix. */
    static String baseType(String type) {
        int paren = type.indexOf('(');
        return (paren >= 0 ? type.substring(0, paren) : type).trim().toUpperCase(Locale.ROOT);
    }

    /** Normalised name: lower-cased with every non-alphanumeric stripped. */
    static String normaliseName(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    // -------------------------------------------------------------- compare

    @Transactional
    public SchemaComparisonResponse compare(CompareSchemasRequest request) {
        SchemaDto legacy = request.legacySchema();
        SchemaDto modern = request.modernSchema();
        List<FlatField> legacyFields = flatten(legacy);
        List<FlatField> modernFields = flatten(modern);

        Map<String, FlatField> modernByNorm = new LinkedHashMap<>();
        for (FlatField f : modernFields) {
            modernByNorm.putIfAbsent(normaliseName(f.name()), f);
        }
        Map<String, Integer> modernClaimCount = new LinkedHashMap<>();
        List<FieldComparisonDto> fieldComparisons = new ArrayList<>();
        List<String> missingFields = new ArrayList<>();
        List<IncompatibleTypeDto> incompatibleTypes = new ArrayList<>();
        List<String> mandatoryFieldsMissing = new ArrayList<>();
        List<String> dataQualityIssues = new ArrayList<>();
        List<FlatField> matchedModern = new ArrayList<>();

        for (FlatField legacyField : legacyFields) {
            String legacyNorm = normaliseName(legacyField.name());
            FlatField modernField = modernByNorm.get(legacyNorm);
            String matchType;
            String note;
            if (modernField != null) {
                if (baseType(legacyField.type()).equals(baseType(modernField.type()))) {
                    matchType = "EXACT";
                    note = "Same field name and type in both schemas"
                            + lengthNote(legacyField, modernField);
                } else {
                    matchType = "TYPE_MISMATCH";
                    note = "Same field name but different type: "
                            + legacyField.type() + " vs " + modernField.type();
                    incompatibleTypes.add(new IncompatibleTypeDto(
                            legacyField.name(), legacyField.type(), modernField.type()));
                }
            } else {
                modernField = findRenamed(legacyField, modernFields);
                if (modernField != null) {
                    matchType = "RENAMED";
                    note = "Field renamed: " + legacyField.name() + " → " + modernField.name();
                    if (!baseType(legacyField.type()).equals(baseType(modernField.type()))) {
                        note += " (types also differ: " + legacyField.type()
                                + " vs " + modernField.type() + ")";
                        incompatibleTypes.add(new IncompatibleTypeDto(
                                legacyField.name(), legacyField.type(), modernField.type()));
                    }
                } else {
                    matchType = "MISSING_IN_MODERN";
                    note = "Legacy field has no counterpart in the modern schema";
                    missingFields.add(legacyField.name());
                    if (!legacyField.nullable()) {
                        mandatoryFieldsMissing.add(legacyField.name());
                    }
                    modernField = null;
                }
            }
            if (modernField != null) {
                matchedModern.add(modernField);
                modernClaimCount.merge(modernField.name(), 1, Integer::sum);
                checkDataQuality(legacyField, modernField, dataQualityIssues);
            }
            fieldComparisons.add(new FieldComparisonDto(
                    legacyField.name(),
                    modernField == null ? null : modernField.name(),
                    legacyField.type(),
                    modernField == null ? null : modernField.type(),
                    matchType, note));
        }

        List<String> duplicateCandidates = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : modernClaimCount.entrySet()) {
            if (entry.getValue() > 1) {
                duplicateCandidates.add(entry.getKey());
            }
        }

        for (FlatField modernField : modernFields) {
            if (!matchedModern.contains(modernField)) {
                fieldComparisons.add(new FieldComparisonDto(
                        null, modernField.name(), null, modernField.type(),
                        "MISSING_IN_LEGACY",
                        "Modern field has no counterpart in the legacy schema"));
            }
        }

        long exact = fieldComparisons.stream().filter(c -> "EXACT".equals(c.matchType())).count();
        long renamed = fieldComparisons.stream().filter(c -> "RENAMED".equals(c.matchType())).count();
        long typeMismatch = fieldComparisons.stream()
                .filter(c -> "TYPE_MISMATCH".equals(c.matchType())).count();
        long missingModern = fieldComparisons.stream()
                .filter(c -> "MISSING_IN_MODERN".equals(c.matchType())).count();
        long missingLegacy = fieldComparisons.stream()
                .filter(c -> "MISSING_IN_LEGACY".equals(c.matchType())).count();
        String summary = "Compared %d legacy fields against %d modern fields: %d exact, %d renamed, "
                .formatted(legacyFields.size(), modernFields.size(), exact, renamed)
                + "%d type mismatches, %d missing in modern, %d missing in legacy."
                .formatted(typeMismatch, missingModern, missingLegacy);

        SchemaComparison saved = comparisons.save(new SchemaComparison(
                legacy.name(), modern.name(),
                toJson(fieldComparisons), toJson(missingFields), toJson(incompatibleTypes),
                toJson(mandatoryFieldsMissing), toJson(duplicateCandidates),
                toJson(dataQualityIssues), summary));
        return toResponse(saved);
    }

    private FlatField findRenamed(FlatField legacyField, List<FlatField> modernFields) {
        String legacyNorm = normaliseName(legacyField.name());
        String synonymTarget = SYNONYMS.get(legacyNorm);
        if (synonymTarget != null) {
            for (FlatField modern : modernFields) {
                if (normaliseName(modern.name()).equals(synonymTarget)) {
                    return modern;
                }
            }
        }
        // Legacy CUST_/ACCT_/TXN_/LOAN_ prefix: the modern name ends with the
        // remainder, e.g. CUST_NAME → customerName, ACCT_NO → accountNumber.
        String lower = legacyField.name().toLowerCase(Locale.ROOT);
        for (String prefix : LEGACY_PREFIXES) {
            if (lower.startsWith(prefix)) {
                String remainder = normaliseName(lower.substring(prefix.length()));
                for (FlatField modern : modernFields) {
                    if (normaliseName(modern.name()).endsWith(remainder)) {
                        return modern;
                    }
                }
            }
        }
        return null;
    }

    private void checkDataQuality(FlatField legacyField, FlatField modernField,
                                  List<String> issues) {
        String legacyBase = baseType(legacyField.type());
        String modernBase = baseType(modernField.type());
        if ("DECIMAL".equals(legacyBase) && "INT".equals(modernBase)
                || "NUMERIC".equals(legacyBase) && "INT".equals(modernBase)) {
            issues.add("Field " + legacyField.name() + ": " + legacyField.type()
                    + " → " + modernField.type() + " loses fractional values");
        }
        if ("VARCHAR".equals(legacyBase) && "VARCHAR".equals(modernBase)) {
            int legacyLen = lengthOf(legacyField.type());
            int modernLen = lengthOf(modernField.type());
            if (legacyLen > 0 && modernLen > 0 && modernLen < legacyLen) {
                issues.add("Field " + legacyField.name() + ": VARCHAR length shrinks from "
                        + legacyLen + " to " + modernLen + " — long values would be truncated");
            }
        }
        if (!legacyField.nullable() && modernField.nullable()) {
            issues.add("Field " + legacyField.name()
                    + ": mandatory in the legacy schema but nullable in the modern schema");
        }
    }

    private String lengthNote(FlatField legacyField, FlatField modernField) {
        if ("VARCHAR".equals(baseType(legacyField.type()))
                && !legacyField.type().equals(modernField.type())) {
            return " (length differs: " + legacyField.type() + " vs " + modernField.type() + ")";
        }
        return "";
    }

    private static int lengthOf(String type) {
        Matcher m = Pattern.compile("\\((\\d+)").matcher(type);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static List<FlatField> flatten(SchemaDto schema) {
        List<FlatField> flat = new ArrayList<>();
        if (schema.tables() == null) {
            return flat;
        }
        for (SchemaTableDto table : schema.tables()) {
            if (table.fields() == null) {
                continue;
            }
            for (SchemaFieldDto field : table.fields()) {
                flat.add(new FlatField(table.name(), field.name(), field.type(), field.nullable()));
            }
        }
        return flat;
    }

    public Page<SchemaComparisonResponse> list(Pageable pageable) {
        return comparisons.findAll(pageable).map(this::toResponse);
    }

    public SchemaComparisonResponse get(Long id) {
        return toResponse(comparisons.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Schema comparison not found: " + id)));
    }

    private SchemaComparisonResponse toResponse(SchemaComparison c) {
        return new SchemaComparisonResponse(
                c.getId(), c.getLegacyName(), c.getModernName(), c.getComparedAt(),
                fromJson(c.getFieldComparisonsJson(), new TypeReference<List<FieldComparisonDto>>() {
                }),
                fromJson(c.getMissingFieldsJson(), new TypeReference<List<String>>() {
                }),
                fromJson(c.getIncompatibleTypesJson(), new TypeReference<List<IncompatibleTypeDto>>() {
                }),
                fromJson(c.getMandatoryFieldsMissingJson(), new TypeReference<List<String>>() {
                }),
                fromJson(c.getDuplicateCandidatesJson(), new TypeReference<List<String>>() {
                }),
                fromJson(c.getDataQualityIssuesJson(), new TypeReference<List<String>>() {
                }),
                c.getSummary());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise schema comparison", ex);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not read stored schema comparison", ex);
        }
    }

    /** One flattened field, remembering which table it came from. */
    private record FlatField(String table, String name, String type, boolean nullable) {
    }
}
