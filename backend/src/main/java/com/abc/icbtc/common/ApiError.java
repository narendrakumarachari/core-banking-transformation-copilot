package com.abc.icbtc.common;

import java.time.Instant;

/** Structured error body returned by {@link GlobalExceptionHandler}. */
public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}
