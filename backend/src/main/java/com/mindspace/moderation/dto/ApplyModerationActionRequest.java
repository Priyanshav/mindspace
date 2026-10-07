package com.mindspace.moderation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * A moderator's decision.
 *
 * @param targetType POST, COMMENT, CONTENT_ITEM or USER
 * @param targetId   what the decision is about
 * @param action     REMOVE, RESTORE, WARN, SUSPEND or DISMISS
 * @param reason     why, in the moderator's own words
 * @param flagId     the queue item this answers, if any
 */
public record ApplyModerationActionRequest(

        @NotBlank(message = "Please say what kind of thing you're moderating.")
        String targetType,

        @NotNull(message = "Please say what you're moderating.")
        UUID targetId,

        @NotBlank(message = "Please choose an action.")
        String action,

        /*
         * A minimum length, not just NotBlank.
         *
         * "spam" and "." are technically reasons and are useless three months
         * later when the user appeals, or when someone audits whether the
         * rules are being applied consistently. Twenty characters is roughly
         * one clause, which is enough to say what rule was broken. Being
         * mildly annoying to a moderator in a hurry is the point.
         */
        @NotBlank(message = "Please write why you're taking this action.")
        @Size(min = 20, max = 2000,
                message = "Please write at least a sentence explaining the decision - "
                        + "it may need to be defended in an appeal.")
        String reason,

        UUID flagId
) {
}
