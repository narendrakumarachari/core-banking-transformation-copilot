package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.util.List;

/** Generated migration code templates (M11). Every artifact carries the
 * "Generated template — review before use" header (see the template
 * strings themselves); nothing generated here is a validated migration. */
public record MigrationTemplateResponse(
        Long id,
        String applicationName,
        int mappingCount,
        boolean usedApprovedOnly,
        String sqlTemplate,
        String javaMappingClass,
        List<String> validationRules,
        String reconciliationReport,
        Instant generatedAt) {
}
