package com.mindspace.exercises.dto;

import java.time.LocalDate;

/**
 * A streak, and whether it is still alive.
 *
 * @param streakType        MOOD_LOG or EXERCISE
 * @param currentCount      consecutive days right now
 * @param longestCount      the best run so far
 * @param lastActivityDate  the last day that counted
 * @param activeToday       whether today has already been counted
 * @param atRisk            true when yesterday counted and today has not yet,
 *                          so the UI can nudge gently instead of announcing a
 *                          loss after the fact
 */
public record StreakResponse(
        String streakType,
        int currentCount,
        int longestCount,
        LocalDate lastActivityDate,
        boolean activeToday,
        boolean atRisk
) {
}
