package com.mindspace.exercises.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of "exercises I have finished".
 *
 * @param exerciseId      the exercise that was completed
 * @param title           the exercise's title at the time this is read, or
 *                        "Removed exercise" when the exercise has since been
 *                        deleted. The completion is kept either way: a streak
 *                        someone earned should not disappear because we retired
 *                        a breathing exercise.
 * @param completedAt     when they finished it
 * @param durationSeconds how long they spent, or null - the client sends this
 *                        only when a timer was actually running, and a guessed
 *                        duration is worse than none
 * @param privateNote     the user's own note, or null. Private to them; it is
 *                        never shown to a practitioner or included in any
 *                        export a practitioner can read.
 */
public record ExerciseCompletionResponse(
        UUID exerciseId,
        String title,
        Instant completedAt,
        Integer durationSeconds,
        String privateNote) {
}
