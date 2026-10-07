package com.mindspace.appointments.dto;

/**
 * One line of "who has opened this clinical note".
 *
 * <p>Shown to the practitioner who wrote the note, so that unexpected access
 * is something they can notice themselves rather than something only an
 * administrator could find in an audit table.
 *
 * @param viewerName the reader's display name, or "Deleted account" when the
 *                   user record is gone. Never null: an unattributed row in an
 *                   access log is worse than useless, because it looks like a
 *                   rendering bug rather than a real event.
 * @param viewedAt   when they opened it, as an ISO-8601 instant
 */
public record NoteAccessLogEntry(String viewerName, String viewedAt) {
}
