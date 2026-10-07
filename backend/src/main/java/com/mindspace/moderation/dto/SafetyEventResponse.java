package com.mindspace.moderation.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One safety event in the review queue.
 *
 * <p><b>There is no field here for what the person wrote.</b> That is not an
 * omission - see {@code SafetyEvent} for the reasoning. A reviewer sees who,
 * when, how severe, and what the platform already did. If they need to reach
 * the person, they contact them; they do not read a transcript.
 *
 * @param id           the event id
 * @param userId       who wrote the concerning thing
 * @param userName     their display name, so a reviewer can reach out
 * @param source       CHATBOT, POST, COMMENT, MOOD_ENTRY or MOOD_TREND
 * @param severity     HIGH, MEDIUM or LOW
 * @param actionTaken  what the platform did automatically
 * @param detectedAt   when
 * @param reviewedAt   when a human looked, null if nobody has
 * @param reviewerName who looked, null if nobody has
 * @param reviewerNote what the reviewer recorded, or null while nobody has
 *                     reviewed it
 */
public record SafetyEventResponse(
        UUID id,
        UUID userId,
        String userName,
        String source,
        String severity,
        String actionTaken,
        Instant detectedAt,
        Instant reviewedAt,
        String reviewerName,
        String reviewerNote
) {
}
