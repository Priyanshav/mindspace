package com.mindspace.moderation.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A recorded moderation decision.
 *
 * @param id                the action id
 * @param targetType        what kind of thing it was about
 * @param targetId          which one
 * @param action            what was done
 * @param reason            why
 * @param moderatorName     who decided, or "Deleted user" if they have left
 * @param createdAt         when
 */
public record ModerationActionResponse(
        UUID id,
        String targetType,
        UUID targetId,
        String action,
        String reason,
        String moderatorName,
        Instant createdAt
) {
}
