package com.abc.icbtc.web.dto;

import java.util.List;

/** A parsed schema: a name plus its tables and fields. */
public record SchemaDto(String name, List<SchemaTableDto> tables) {
}
