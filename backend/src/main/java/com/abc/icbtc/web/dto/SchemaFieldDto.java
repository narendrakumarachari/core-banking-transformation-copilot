package com.abc.icbtc.web.dto;

/** One field (column) of a schema table. Types are normalised to upper case. */
public record SchemaFieldDto(String name, String type, boolean nullable) {
}
