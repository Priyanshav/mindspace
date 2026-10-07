package com.mindspace.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * What a new user sends to create an account.
 *
 * <p>Every field is validated here, at the edge, before any business logic
 * runs. The messages are written to be shown directly to a person, in a warm
 * tone rather than a technical one.
 *
 * @param applyAsPsychiatrist when true the account starts as
 *                            PSYCHIATRIST_PENDING instead of USER. It grants
 *                            almost nothing until an admin verifies them, so
 *                            it is safe for the applicant to choose this
 *                            themselves.
 */
public record SignupRequest(

        @NotBlank(message = "Please enter your email address.")
        @Email(message = "That doesn't look like a valid email address.")
        @Size(max = 255)
        String email,

        @NotBlank(message = "Please choose a username.")
        @Pattern(regexp = "^[a-z0-9_]{3,30}$",
                message = "Usernames can use lowercase letters, numbers and underscores, 3-30 characters.")
        String username,

        @NotBlank(message = "Please enter your name.")
        @Size(min = 1, max = 80, message = "Your name can be up to 80 characters.")
        String displayName,

        // 12 characters minimum. Length does far more for password strength
        // than forcing symbols and mixed case, which mostly produces
        // "Password1!" and a note on a sticky pad.
        @NotBlank(message = "Please choose a password.")
        @Size(min = 12, max = 200, message = "Please use at least 12 characters.")
        String password,

        @NotBlank(message = "We need your timezone to keep your daily check-in accurate.")
        @Size(max = 64)
        String timezone,

        boolean applyAsPsychiatrist,

        // Recorded in the consents table with the document version. Required.
        boolean acceptedTerms,
        boolean consentedToHealthDataProcessing
) {
}
