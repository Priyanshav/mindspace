package com.mindspace.users.dto;

import com.mindspace.users.ThemePreference;

/**
 * The signed-in user's own preferences.
 *
 * @param theme         the theme they chose
 * @param reducedMotion their explicit choice, or null when they have not made
 *                      one and the client should defer to the operating
 *                      system
 */
public record SettingsResponse(
        ThemePreference theme,
        Boolean reducedMotion
) {
}
