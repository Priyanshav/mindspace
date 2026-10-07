package com.mindspace.mood.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One mood entry as the API returns it.
 *
 * @param id         the entry's id
 * @param entryDate  the user's local date this entry belongs to
 * @param moodScore  1 to 5
 * @param moodLabel  the human name for the score, so the UI and the API always
 *                   agree on what a 3 is called
 * @param note       the user's optional note, may be null
 * @param createdAt  when it was first logged
 * @param updatedAt  when it was last edited
 */
public record MoodEntryResponse(
        UUID id,
        LocalDate entryDate,
        int moodScore,
        String moodLabel,
        String note,
        Instant createdAt,
        Instant updatedAt
) {
}
