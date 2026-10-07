package com.mindspace.social.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A user reporting a post or comment.
 *
 * @param reasonCode one of a fixed set chosen in the UI
 * @param details    optional free text explaining the report
 */
public record ReportRequest(

        @NotBlank(message = "Please choose a reason.")
        @Size(max = 40)
        String reasonCode,

        @Size(max = 1000, message = "Please keep the details under 1000 characters.")
        String details
) {
}
