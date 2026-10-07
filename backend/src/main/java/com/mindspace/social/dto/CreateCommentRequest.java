package com.mindspace.social.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * A reply on a post.
 *
 * @param body            the comment text
 * @param parentCommentId the comment being replied to, or null for top level
 */
public record CreateCommentRequest(

        @NotBlank(message = "Please write something before posting.")
        @Size(max = 1000, message = "Please keep your comment under 1000 characters.")
        String body,

        UUID parentCommentId
) {
}
