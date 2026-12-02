package com.mindspace.auth.dto;

import java.util.Set;
import java.util.UUID;

/**
 * Everything the frontend needs about the signed-in user to draw the app shell.
 *
 * <p>Fetched once when the app loads, from {@code GET /api/auth/me}. It exists
 * because the sign-in response is not enough on its own: the browser may still
 * hold a valid refresh token from a previous visit, in which case there was no
 * sign-in this time and nothing told the app who the user is.
 *
 * <p>It deliberately carries the theme and the reduced-motion setting. Those
 * decide how the very first screen is painted, and fetching them separately
 * would mean rendering in the default theme and then flipping - a visible flash
 * of the wrong colours on every page load.
 *
 * @param id                the user's id
 * @param email             the user's email address
 * @param username          the handle shown on posts
 * @param displayName       the name shown in the UI
 * @param bio               short self-description, may be null
 * @param avatarMediaId     id of the avatar image, null if none set
 * @param avatarUrl         signed image URL for the avatar, null if none set
 * @param timezone          IANA zone, decides what "today" means for this user
 * @param locale            language preference
 * @param emailVerified     whether the address has been confirmed
 * @param theme             which of the six themes to render
 * @param reducedMotion     null means "follow the operating system setting"
 * @param roles             role codes, for showing and hiding whole sections
 * @param permissions       the flat permission set, for individual controls
 */
public record CurrentUserResponse(
        UUID id,
        String email,
        String username,
        String displayName,
        String bio,
        UUID avatarMediaId,
        String avatarUrl,
        String timezone,
        String locale,
        boolean emailVerified,
        String theme,
        Boolean reducedMotion,
        Set<String> roles,
        Set<String> permissions
) {
}
