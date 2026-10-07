package com.mindspace.notifications.dto;

import java.util.List;

/**
 * A page of notifications plus the unread count.
 *
 * <p>The count comes back with the list so the bell badge and the menu stay
 * consistent. Fetching them separately means two requests that can disagree,
 * and a badge showing "3" over an empty list looks broken.
 *
 * @param notifications newest first
 * @param unreadCount   across all of the user's notifications, not just this page
 * @param hasMore       whether another page exists
 */
public record NotificationPage(
        List<NotificationResponse> notifications,
        long unreadCount,
        boolean hasMore
) {
}
