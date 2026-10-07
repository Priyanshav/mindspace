package com.mindspace.moderation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A reviewer closing off a safety event.
 *
 * @param note what they did about it
 */
public record ReviewSafetyEventRequest(

        /*
         * Required, and long enough to be a sentence, for the same reason a
         * moderation action needs a reason. "Reviewed" tells the next person
         * nothing, and the next person may be looking at a pattern across
         * several events for the same user.
         */
        @NotBlank(message = "Please record what you did about this.")
        @Size(min = 15, max = 2000,
                message = "Please write at least a sentence about what you did.")
        String note
) {
}
