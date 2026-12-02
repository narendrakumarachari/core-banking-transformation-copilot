package com.abc.icbtc.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Login request. The username is the user's login email address. */
public record LoginRequest(
        @NotBlank(message = "username must not be blank") String username,
        @NotBlank(message = "password must not be blank") String password) {
}
