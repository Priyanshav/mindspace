package com.mindspace.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * @param rememberMe when true the refresh token lasts 30 days instead of 1 day.
 *                   A shared computer is a real scenario, so this is opt-in.
 */
public record LoginRequest(
        @NotBlank(message = "Please enter your email address.") String email,
        @NotBlank(message = "Please enter your password.") String password,
        boolean rememberMe
) {
}
