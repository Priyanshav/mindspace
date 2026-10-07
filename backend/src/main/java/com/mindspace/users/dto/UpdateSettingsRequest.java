package com.mindspace.users.dto;

import com.mindspace.users.ThemePreference;

/**
 * A change to the signed-in user's own preferences.
 *
 * <p>Every field is optional. A null means "leave this one alone", so the
 * theme picker can save a theme without having to echo back a reduced-motion
 * setting it never showed the user.
 *
 * @param theme         which of the six themes to use, or null to leave it
 * @param reducedMotion true to turn animation off, false to turn it on, or
 *                      null to leave it. Three states rather than two on
 *                      purpose: null means "I have not chosen", and the
 *                      client then follows the operating system's own
 *                      prefers-reduced-motion setting instead of overriding
 *                      it with a default we invented
 */
public record UpdateSettingsRequest(
        ThemePreference theme,
        Boolean reducedMotion
) {
}
