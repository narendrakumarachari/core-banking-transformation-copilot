package com.abc.icbtc.web.dto;

import java.time.Instant;
import java.util.List;

/** A demo-validation run (M16 step 10). */
public record ValidationRunResponse(
        Long id,
        String applicationName,
        Instant runAt,
        List<ValidationResultDto> results,
        int passedCount,
        int failedCount,
        int totalCount) {
}
