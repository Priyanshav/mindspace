package com.mindspace.content.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * An administrator's decision on a library upload.
 *
 * @param approve true to publish, false to reject
 * @param reason  why; required either way
 */
public record ReviewContentRequest(

        boolean approve,

        /*
         * Required for an approval too, not just a rejection.
         *
         * "Checked the audio for distressing content, fine for the sleep
         * section" is what makes a later audit of the library possible. An
         * approval with no note is indistinguishable from nobody having
         * looked.
         */
        @NotBlank(message = "Please record why you're making this decision.")
        @Size(min = 10, max = 2000, message = "Please write at least a short note.")
        String reason
) {
}
