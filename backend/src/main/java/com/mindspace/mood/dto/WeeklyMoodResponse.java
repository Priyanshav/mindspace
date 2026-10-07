package com.mindspace.mood.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * A Monday-to-Sunday week of mood data, ready to draw.
 *
 * <p>Weeks are fixed Monday to Sunday rather than "the last seven days" so
 * that "this week" means the same thing every time the user looks at it, and
 * so this week can be compared with last week.
 *
 * <p>{@code days} always has exactly seven entries, in order. The frontend can
 * therefore map straight onto seven columns without any date arithmetic of its
 * own - which is where off-by-one week bugs normally come from.
 *
 * @param weekStart      the Monday
 * @param weekEnd        the Sunday
 * @param days           exactly seven days, Monday first, gaps included
 * @param averageScore   mean of the days that were logged, null if none were
 * @param daysLogged     how many of the seven have a check-in
 * @param previousWeekStart  the Monday before, for the "back" button
 * @param nextWeekStart      the Monday after, or null if that is in the future
 */
public record WeeklyMoodResponse(
        LocalDate weekStart,
        LocalDate weekEnd,
        List<WeeklyMoodDay> days,
        Double averageScore,
        int daysLogged,
        LocalDate previousWeekStart,
        LocalDate nextWeekStart
) {
}
