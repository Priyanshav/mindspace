package com.mindspace.auth.dto;

import java.util.Set;

/**
 * What the client receives after a successful sign-in or refresh.
 *
 * <p>The roles and permissions are included so the frontend can hide menu items
 * the user cannot use. That is a convenience for the interface only - the
 * server checks permissions on every request regardless, so editing this list
 * in the browser achieves nothing.
 */
public record TokenResponse(
        String accessToken,
        String refreshToken,
        long accessTokenExpiresInSeconds,
        String displayName,
        String username,
        Set<String> roles,
        Set<String> permissions,
        boolean emailVerified
) {
}
