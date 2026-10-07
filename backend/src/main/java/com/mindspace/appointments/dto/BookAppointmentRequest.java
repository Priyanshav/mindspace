package com.mindspace.appointments.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * A patient booking a slot.
 *
 * <p>Only the start time is sent. The end is worked out from the
 * practitioner's session length, so a client cannot ask for a three-hour
 * session in a fifty-minute slot.
 *
 * @param psychiatristProfileId who to see
 * @param startsAt              the exact moment the session starts
 * @param patientNote           what they want to talk about, optional
 */
public record BookAppointmentRequest(

        @NotNull(message = "Please choose a practitioner.")
        UUID psychiatristProfileId,

        @NotNull(message = "Please choose a time.")
        Instant startsAt,

        @Size(max = 1000, message = "Please keep your note under 1000 characters.")
        String patientNote
) {
}
