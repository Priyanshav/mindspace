package com.mindspace.moderation.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One thing waiting for a moderator's decision.
 *
 * <p>Carries the content itself, not just an id. A moderator who has to click
 * through to see what they are deciding about will make worse decisions and
 * make them slower, and a queue that is slow to work through is a queue that
 * does not get worked through.
 *
 * @param flagId            the flag to resolve
 * @param targetType        POST, COMMENT, CONTENT_ITEM or USER
 * @param targetId          what was flagged
 * @param source            AUTO_KEYWORD, AUTO_NSFW or HUMAN_REPORT
 * @param flagType          e.g. SELF_HARM or HARASSMENT
 * @param score             automated confidence from 0 to 1, null for human reports
 * @param flaggedAt         when it entered the queue
 * @param contentPreview    the text being judged, or a note if it is gone
 * @param authorUserId      who wrote it, null if unknown
 * @param authorDisplayName who wrote it, for context. null when the author is
 *                          unknown or has deleted their account - the flag
 *                          outlives the person, so the client has to be ready
 *                          for a missing name rather than assuming one
 * @param currentlyVisible  whether it is still on the platform right now
 * @param reportCount       how many separate people reported it
 * @param reportReasons     the distinct reasons they gave
 * @param safetySignal      URGENT when the crisis check fired, so the UI can
 *                          put this at the top and colour it differently.
 *                          null - not the string "NONE" - for ordinary flags,
 *                          so the client can test it for truthiness
 */
public record ModerationQueueItem(
        UUID flagId,
        String targetType,
        UUID targetId,
        String source,
        String flagType,
        BigDecimal score,
        Instant flaggedAt,
        String contentPreview,
        UUID authorUserId,
        String authorDisplayName,
        boolean currentlyVisible,
        long reportCount,
        List<String> reportReasons,
        String safetySignal
) {
}
