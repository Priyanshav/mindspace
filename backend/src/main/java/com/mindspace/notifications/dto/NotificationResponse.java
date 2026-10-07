package com.mindspace.notifications.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One notification, as the bell menu shows it.
 *
 * @param id        the notification id
 * @param type      e.g. APPOINTMENT_CONFIRMED, used to pick an icon
 * @param title     one line, safe to read on a lock screen
 * @param body      optional detail
 * @param linkUrl   a relative path to open when clicked, or null
 * @param read      whether it has been seen
 * @param createdAt when it arrived
 */
public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        String linkUrl,
        boolean read,
        Instant createdAt
) {
}
