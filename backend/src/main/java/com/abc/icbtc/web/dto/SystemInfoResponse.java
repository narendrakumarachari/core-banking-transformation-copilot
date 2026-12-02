package com.abc.icbtc.web.dto;

/**
 * Runtime system information. The frontend renders the
 * provider chip from this instead of a hard-coded "Demo AI — mock
 * provider" label: {@code provider} is the configured LLM provider id
 * (e.g. {@code "mock"} or {@code "gemini"}), {@code model} its model id,
 * and {@code version} the application version.
 */
public record SystemInfoResponse(String provider, String model, String version) {
}
