package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Generated migration code templates. Templates
 * are generated from the application's migration mappings — approved ones
 * when any exist — and are UNVALIDATED by construction: every artifact
 * carries the header "Generated template — review before use; not a
 * validated migration." Nothing here is ever applied automatically; a human
 * must review the template before it is used in a real migration.
 */
@Entity
@Table(name = "migration_templates")
public class MigrationTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    @Column(name = "mapping_count", nullable = false)
    private int mappingCount;

    @Column(name = "used_approved_only", nullable = false)
    private boolean usedApprovedOnly;

    @Column(name = "sql_template", nullable = false, columnDefinition = "TEXT")
    private String sqlTemplate;

    @Column(name = "java_mapping_class", nullable = false, columnDefinition = "TEXT")
    private String javaMappingClass;

    /** JSON array of validation-rule strings. */
    @Column(name = "validation_rules_json", nullable = false, columnDefinition = "TEXT")
    private String validationRulesJson;

    @Column(name = "reconciliation_report", nullable = false, columnDefinition = "TEXT")
    private String reconciliationReport;

    @Column(name = "generated_at", nullable = false, updatable = false)
    private Instant generatedAt = Instant.now();

    @Column(name = "generated_by", length = 160)
    private String generatedBy;

    protected MigrationTemplate() {
        // JPA
    }

    public MigrationTemplate(String applicationName, int mappingCount, boolean usedApprovedOnly,
                             String sqlTemplate, String javaMappingClass,
                             String validationRulesJson, String reconciliationReport,
                             String generatedBy) {
        this.applicationName = applicationName;
        this.mappingCount = mappingCount;
        this.usedApprovedOnly = usedApprovedOnly;
        this.sqlTemplate = sqlTemplate;
        this.javaMappingClass = javaMappingClass;
        this.validationRulesJson = validationRulesJson;
        this.reconciliationReport = reconciliationReport;
        this.generatedBy = generatedBy;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public int getMappingCount() {
        return mappingCount;
    }

    public boolean isUsedApprovedOnly() {
        return usedApprovedOnly;
    }

    public String getSqlTemplate() {
        return sqlTemplate;
    }

    public String getJavaMappingClass() {
        return javaMappingClass;
    }

    public String getValidationRulesJson() {
        return validationRulesJson;
    }

    public String getReconciliationReport() {
        return reconciliationReport;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public String getGeneratedBy() {
        return generatedBy;
    }
}
