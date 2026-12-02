package com.abc.icbtc.web.dto;

/** One item of the 13-item go-live readiness checklist. */
public record ChecklistItem(
        String item,
        String status,
        String detail) {
}
