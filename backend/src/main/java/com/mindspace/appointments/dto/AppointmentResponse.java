package com.mindspace.appointments.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A booking as either side sees it.
 *
 * <p>{@code videoJoinUrl} is only filled in when the session is confirmed and
 * close enough to start. A permanent link would sit in an inbox for weeks, and
 * a Jitsi room's only protection is that nobody else knows its name.
 *
 * @param id                    the booking id
 * @param psychiatristProfileId the practitioner's profile
 * @param psychiatristName      their name, so no second request is needed
 * @param patientUserId         the patient
 * @param patientName           their name, for the practitioner's diary
 * @param startsAt              start moment, always UTC in JSON
 * @param endsAt                end moment
 * @param status                REQUESTED, CONFIRMED, and so on
 * @param priceCents            agreed price in the smallest currency unit
 * @param currency              ISO currency code
 * @param patientNote           what the patient wrote when booking, or null
 *                              if they wrote nothing. Most bookings have no
 *                              note, so this is the common case rather than
 *                              the edge one
 * @param videoJoinUrl          the room link, or null if not joinable yet
 * @param canJoinNow            whether the join button should be live
 * @param cancellationReason    why it was called off, or null if it was not
 *                              cancelled
 * @param hasNote               whether a clinical note exists, without its text
 * @param noteSharedWithMe      whether the patient may read that note
 */
public record AppointmentResponse(
        UUID id,
        UUID psychiatristProfileId,
        String psychiatristName,
        UUID patientUserId,
        String patientName,
        Instant startsAt,
        Instant endsAt,
        String status,
        int priceCents,
        String currency,
        String patientNote,
        String videoJoinUrl,
        boolean canJoinNow,
        String cancellationReason,
        boolean hasNote,
        boolean noteSharedWithMe
) {
}
