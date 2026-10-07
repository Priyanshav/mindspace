package com.mindspace.mood.dto;

/**
 * The summary shown above the weekly graph.
 *
 * <p>Every number here is descriptive, never diagnostic. The product does not
 * tell anyone what their mood data means about their health; it shows them what
 * they recorded and lets them draw their own conclusions or take it to a
 * professional.
 *
 * @param totalEntries        how many check-ins ever
 * @param currentStreakDays   consecutive days logged, counting back from today
 *                            or yesterday
 * @param longestStreakDays   the best run so far
 * @param thisWeekAverage     mean score for the current Monday-Sunday week
 * @param lastWeekAverage     mean score for the week before, null if no data
 * @param weekOverWeekChange  this week minus last week, null if either is empty
 */
public record MoodInsightsResponse(
        long totalEntries,
        int currentStreakDays,
        int longestStreakDays,
        Double thisWeekAverage,
        Double lastWeekAverage,
        Double weekOverWeekChange
) {
}
