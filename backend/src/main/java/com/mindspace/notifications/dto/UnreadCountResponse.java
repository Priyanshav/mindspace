package com.mindspace.notifications.dto;

/**
 * Just the number on the notification bell.
 *
 * <p>A whole endpoint for one integer, because the badge is polled on a timer
 * and fetching the full notification list to draw a number would transfer
 * kilobytes every minute for every signed-in user.
 *
 * <p>It is wrapped in an object rather than returned as a bare {@code 4}
 * because a bare JSON number is a dead end: adding a second field later - "and
 * 2 of them are urgent" - would be a breaking change for every client. An
 * object can grow.
 *
 * @param unreadCount how many unread notifications the caller has. Zero is
 *                    normal and common.
 */
public record UnreadCountResponse(long unreadCount) {
}
