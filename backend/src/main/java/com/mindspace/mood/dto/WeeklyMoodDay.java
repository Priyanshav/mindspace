package com.mindspace.mood.dto;

import java.time.LocalDate;

/**
 * One column of the weekly graph.
 *
 * <p>A day with no check-in is still returned, with a null score. That is
 * deliberate: the graph needs a gap on Thursday, not a shorter week. Filtering
 * missing days out client-side would silently shift Friday's bar into
 * Thursday's slot, quietly misrepresenting someone's week.
 *
 * @param date       the calendar date
 * @param dayLabel   "Mon", "Tue", ... for the axis
 * @param moodScore  1 to 5, or null if nothing was logged that day
 * @param moodLabel  the name for the score, or null
 * @param note       the user's note, or null
 * @param isToday    lets the UI highlight today's column
 * @param isFuture   later this week; the UI draws these as empty, not missed
 */
public record WeeklyMoodDay(
        LocalDate date,
        String dayLabel,
        Integer moodScore,
        String moodLabel,
        String note,
        boolean isToday,
        boolean isFuture
) {
}
