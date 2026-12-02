package com.abc.icbtc.web.dto;

/** A field whose legacy and modern types do not agree. */
public record IncompatibleTypeDto(String field, String legacyType, String modernType) {
}
