package com.abc.icbtc.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A synthetic legacy code sample for one application in the inventory.
 * All code is original synthetic code written for ABC Bank's fictional
 * legacy estate — it illustrates the patterns the Legacy Code Analysis
 * Agent detects (COBOL, batch jobs, SOAP, hardcoded business rules).
 */
@Entity
@Table(name = "legacy_code_samples")
public class LegacyCodeSample {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Application name from the inventory, e.g. "Payment Engine". */
    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    /** Language label, e.g. "Java" or "COBOL". */
    @Column(nullable = false, length = 30)
    private String language;

    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected LegacyCodeSample() {
        // JPA
    }

    public LegacyCodeSample(String applicationName, String language, String fileName, String content) {
        this.applicationName = applicationName;
        this.language = language;
        this.fileName = fileName;
        this.content = content;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getLanguage() {
        return language;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
