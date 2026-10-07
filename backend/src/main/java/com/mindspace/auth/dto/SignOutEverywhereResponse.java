package com.mindspace.auth.dto;

/**
 * The result of signing out of every device.
 *
 * <p>The count is included because the settings screen shows it back to the
 * user - "signed out of 3 other devices" is reassuring in a way that a bare
 * "done" is not, and if the number is higher than they expected, that is
 * exactly the sort of thing they should be told about.
 *
 * @param status        always {@code SIGNED_OUT}
 * @param sessionsEnded how many refresh tokens were revoked. Can be 0, which
 *                      is normal: it means this was the only active session.
 *                      An {@code int} rather than {@code Integer} so it can
 *                      never arrive as null.
 */
public record SignOutEverywhereResponse(String status, int sessionsEnded) {
}
