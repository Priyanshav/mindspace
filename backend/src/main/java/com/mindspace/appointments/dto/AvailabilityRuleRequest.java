package com.mindspace.appointments.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

/**
 * One line of a practitioner's weekly working pattern.
 *
 * @param dayOfWeek   0 for Monday through 6 for Sunday
 * @param startTime   when they start, on their own clock
 * @param endTime     when they finish
 * @param slotMinutes how long one session is
 */
public record AvailabilityRuleRequest(

        @NotNull(message = "Please choose a day.")
        @Min(value = 0, message = "Day must be 0 (Monday) to 6 (Sunday).")
        @Max(value = 6, message = "Day must be 0 (Monday) to 6 (Sunday).")
        Integer dayOfWeek,

        @NotNull(message = "Please set a start time.")
        LocalTime startTime,

        @NotNull(message = "Please set an end time.")
        LocalTime endTime,

        @NotNull(message = "Please set a session length.")
        @Min(value = 10, message = "Sessions must be at least 10 minutes.")
        @Max(value = 480, message = "Sessions must be 8 hours or less.")
        Integer slotMinutes
) {
}
