package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotNull;

/** Inbound payload for POST /api/v1/knowledge/feedback. */
public record FeedbackRequest(
        @NotNull Long askId,
        @NotNull Boolean helpful,
        String comment) {
}
