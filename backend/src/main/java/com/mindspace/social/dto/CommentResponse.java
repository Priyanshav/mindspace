package com.mindspace.social.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A comment as the UI shows it.
 *
 * @param id              the comment's id
 * @param postId          the post it belongs to
 * @param authorUserId    who wrote it
 * @param authorName      their display name
 * @param authorUsername  their handle
 * @param authorAvatarMediaId their avatar, may be null
 * @param authorAvatarUrl     signed image URL for their avatar, may be null
 * @param body            the text
 * @param parentCommentId the comment it replies to, or null
 * @param mine            whether the viewer wrote it
 * @param createdAt       when it was written
 */
public record CommentResponse(
        UUID id,
        UUID postId,
        UUID authorUserId,
        String authorName,
        String authorUsername,
        UUID authorAvatarMediaId,
        String authorAvatarUrl,
        String body,
        UUID parentCommentId,
        boolean mine,
        Instant createdAt
) {
}
