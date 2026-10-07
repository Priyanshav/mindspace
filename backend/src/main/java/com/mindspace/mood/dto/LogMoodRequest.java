package com.mindspace.mood.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What the check-in form sends.
 *
 * <p>There is no date field, on purpose. The server works out the user's local
 * date from their timezone. If the client sent the date, a user could log moods
 * for days they did not live through - either by accident in a broken timezone,
 * or deliberately to fill in a streak.
 *
 * @param moodScore 1 to 5, where 1 is Very Sad and 5 is Great
 * @param note      optional free text about the day
 */
public record LogMoodRequest(

        @NotNull(message = "Please choose how you're feeling.")
        @Min(value = 1, message = "Mood must be between 1 and 5.")
        @Max(value = 5, message = "Mood must be between 1 and 5.")
        Integer moodScore,

        @Size(max = 500, message = "Please keep your note under 500 characters.")
        String note
) {
}
