package com.mindspace.security;

import java.util.Set;
import java.util.UUID;

/**
 * Who is making the current request.
 *
 * <p>Built from the access token on every request, so it involves no database
 * lookup. Injected into controllers via {@code @AuthenticationPrincipal}.
 *
 * @param id          the user's id, used for every ownership check
 * @param email       the user's email
 * @param timezone    needed to work out what "today" means for this person
 * @param roles       role codes, for display and coarse checks
 * @param permissions the flat set of permission codes this user holds
 */
public record AuthenticatedUser(
        UUID id,
        String email,
        String timezone,
        Set<String> roles,
        Set<String> permissions
) {
    public boolean hasPermission(String permissionCode) {
        return permissions.contains(permissionCode);
    }

    public boolean hasRole(String roleCode) {
        return roles.contains(roleCode);
    }
}
