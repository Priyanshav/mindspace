package com.mindspace.common.time;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/**
 * Answers "what day is it for this particular user?".
 *
 * <p>This tiny class exists because the mood check-in is once per day, and a
 * day is not the same thing everywhere. If we used the server's clock, a user
 * in Kolkata logging their mood at 00:30 would be recorded against the
 * previous day, and would then be told they had already logged today.
 *
 * <p>Every date decision in the mood module goes through here, so the timezone
 * rule is written down once instead of being re-derived in each service.
 */
@Component
public class UserClock {

    private final Clock clock;

    public UserClock() {
        this(Clock.systemUTC());
    }

    /** Constructor used by tests to freeze time. */
    public UserClock(Clock clock) {
        this.clock = clock;
    }

    /** The user's current local calendar date. */
    public LocalDate today(String ianaTimeZone) {
        return LocalDate.now(clock.withZone(zoneOf(ianaTimeZone)));
    }

    /**
     * The Monday that starts the week containing the given date.
     *
     * <p>The product fixes weeks to Monday-Sunday rather than a rolling seven
     * days, so that "this week" means the same thing to the user every time
     * they look, and comparing one week to the next is meaningful.
     */
    public LocalDate startOfWeek(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** The Sunday that ends the week containing the given date. */
    public LocalDate endOfWeek(LocalDate date) {
        return startOfWeek(date).plusDays(6);
    }

    /**
     * Falls back to UTC for an unrecognised timezone rather than throwing.
     *
     * <p>A bad timezone string should not stop someone from logging how they
     * feel; being one day out is much better than a broken page.
     */
    private ZoneId zoneOf(String ianaTimeZone) {
        try {
            return ZoneId.of(ianaTimeZone);
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }
}
