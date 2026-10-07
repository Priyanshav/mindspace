package com.mindspace.appointments.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * One day of a practitioner's calendar.
 *
 * @param date          the day, in the practitioner's timezone
 * @param dayLabel      "Mon", "Tue", ... for the header
 * @param slots         every slot that day, taken ones included and marked
 * @param anyAvailable  lets the UI dim a fully booked day at a glance
 */
public record DayAvailability(
        LocalDate date,
        String dayLabel,
        List<AvailableSlot> slots,
        boolean anyAvailable
) {
}
