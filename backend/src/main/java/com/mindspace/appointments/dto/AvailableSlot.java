package com.mindspace.appointments.dto;

import java.time.Instant;

/**
 * One bookable slot on the calendar.
 *
 * <p>Taken slots are returned too, marked {@code available: false}, rather than
 * being left out. Showing "10:00 - taken" tells the patient the practitioner
 * works then and is busy; leaving it out looks identical to not working then,
 * and sends them to a different day for no reason.
 *
 * @param startsAt  when the slot starts
 * @param endsAt    when it ends
 * @param available whether it can be booked
 */
public record AvailableSlot(
        Instant startsAt,
        Instant endsAt,
        boolean available
) {
}
