package com.abc.icbtc.service.integrations;

/**
 * Thrown when a real integration is enabled in configuration but cannot
 * be used (for example the API token is missing). Mapped to HTTP 503 by
 * the integration controller — the API never silently falls back to the
 * mock when the real client was requested.
 */
public class IntegrationUnavailableException extends RuntimeException {

    public IntegrationUnavailableException(String message) {
        super(message);
    }
}
