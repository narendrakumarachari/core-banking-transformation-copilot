package com.abc.icbtc.web.dto;

import java.util.List;

/** One table of a parsed schema. */
public record SchemaTableDto(String name, List<SchemaFieldDto> fields) {
}
