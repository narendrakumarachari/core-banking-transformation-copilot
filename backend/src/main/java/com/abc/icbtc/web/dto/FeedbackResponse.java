package com.abc.icbtc.web.dto;

import java.time.Instant;

/** One stored piece of feedback on a Knowledge Assistant answer. */
public record FeedbackResponse(
        Long id,
        Long askId,
        boolean helpful,
        String comment,
        String givenBy,
        Instant givenAt) {
}
