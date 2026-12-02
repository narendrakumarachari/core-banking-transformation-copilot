package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A persisted schema comparison. The comparison
 * itself is deterministic: field matching is by normalised name, type and a
 * small documented synonym map (see
 * {@link com.abc.icbtc.service.SchemaCompareService}). The detailed
 * per-field results are stored as JSON so the response shape stays stable.
 */
@Entity
@Table(name = "schema_comparisons")
public class SchemaComparison {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "legacy_name", nullable = false, length = 200)
    private String legacyName;

    @Column(name = "modern_name", nullable = false, length = 200)
    private String modernName;

    @Column(name = "compared_at", nullable = false, updatable = false)
    private Instant comparedAt = Instant.now();

    /** JSON array of field-comparison objects (see SchemaCompareService). */
    @Column(name = "field_comparisons_json", nullable = false, columnDefinition = "TEXT")
    private String fieldComparisonsJson;

    /** JSON array of legacy field names missing in the modern schema. */
    @Column(name = "missing_fields_json", nullable = false, columnDefinition = "TEXT")
    private String missingFieldsJson;

    /** JSON array of {field, legacyType, modernType} objects. */
    @Column(name = "incompatible_types_json", nullable = false, columnDefinition = "TEXT")
    private String incompatibleTypesJson;

    /** JSON array of NOT NULL legacy field names with no modern counterpart. */
    @Column(name = "mandatory_fields_missing_json", nullable = false, columnDefinition = "TEXT")
    private String mandatoryFieldsMissingJson;

    /** JSON array of modern field names claimed by more than one legacy field. */
    @Column(name = "duplicate_candidates_json", nullable = false, columnDefinition = "TEXT")
    private String duplicateCandidatesJson;

    /** JSON array of data-quality issue descriptions. */
    @Column(name = "data_quality_issues_json", nullable = false, columnDefinition = "TEXT")
    private String dataQualityIssuesJson;

    @Column(columnDefinition = "TEXT")
    private String summary;

    protected SchemaComparison() {
        // JPA
    }

    public SchemaComparison(String legacyName, String modernName, String fieldComparisonsJson,
                            String missingFieldsJson, String incompatibleTypesJson,
                            String mandatoryFieldsMissingJson, String duplicateCandidatesJson,
                            String dataQualityIssuesJson, String summary) {
        this.legacyName = legacyName;
        this.modernName = modernName;
        this.fieldComparisonsJson = fieldComparisonsJson;
        this.missingFieldsJson = missingFieldsJson;
        this.incompatibleTypesJson = incompatibleTypesJson;
        this.mandatoryFieldsMissingJson = mandatoryFieldsMissingJson;
        this.duplicateCandidatesJson = duplicateCandidatesJson;
        this.dataQualityIssuesJson = dataQualityIssuesJson;
        this.summary = summary;
    }

    public Long getId() {
        return id;
    }

    public String getLegacyName() {
        return legacyName;
    }

    public String getModernName() {
        return modernName;
    }

    public Instant getComparedAt() {
        return comparedAt;
    }

    public String getFieldComparisonsJson() {
        return fieldComparisonsJson;
    }

    public String getMissingFieldsJson() {
        return missingFieldsJson;
    }

    public String getIncompatibleTypesJson() {
        return incompatibleTypesJson;
    }

    public String getMandatoryFieldsMissingJson() {
        return mandatoryFieldsMissingJson;
    }

    public String getDuplicateCandidatesJson() {
        return duplicateCandidatesJson;
    }

    public String getDataQualityIssuesJson() {
        return dataQualityIssuesJson;
    }

    public String getSummary() {
        return summary;
    }
}
