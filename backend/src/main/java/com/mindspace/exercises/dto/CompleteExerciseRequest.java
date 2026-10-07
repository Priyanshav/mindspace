package com.mindspace.exercises.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Marking an exercise as done.
 *
 * @param durationSeconds how long they spent, if the client timed it
 * @param privateNote     a note only they will ever see
 */
public record CompleteExerciseRequest(

        @Min(value = 0, message = "Duration can't be negative.")
        @Max(value = 86400, message = "Please check the duration.")
        Integer durationSeconds,

        @Size(max = 1000, message = "Please keep your note under 1000 characters.")
        String privateNote
) {
}
