package com.abc.icbtc.web.dto;

/** Login response. {@code expiresIn} is seconds until the token expires. */
public record LoginResponse(String token, String username, String role, long expiresIn) {
}
