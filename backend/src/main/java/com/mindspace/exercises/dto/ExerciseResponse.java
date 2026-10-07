package com.mindspace.exercises.dto;

import java.util.UUID;

/**
 * An exercise as the library shows it.
 *
 * @param id              the exercise id
 * @param slug            readable identifier for the URL
 * @param title           its name
 * @param kind            BREATHING, CBT_WORKSHEET, and so on
 * @param summary         one line, for the card
 * @param bodyMarkdown    the full text, rendered client-side with escaping on
 * @param durationMinutes roughly how long it takes, may be null
 * @param difficulty      BEGINNER, INTERMEDIATE or ADVANCED
 * @param source          OFFICIAL or PSYCHIATRIST
 * @param authorName      who contributed it, for practitioner submissions
 * @param mediaAssetId    audio or video that goes with it, may be null
 * @param completionCount how many people have finished it
 * @param completedByMe   whether the viewer has done it before
 */
public record ExerciseResponse(
        UUID id,
        String slug,
        String title,
        String kind,
        String summary,
        String bodyMarkdown,
        Short durationMinutes,
        String difficulty,
        String source,
        String authorName,
        UUID mediaAssetId,
        long completionCount,
        boolean completedByMe
) {
}
