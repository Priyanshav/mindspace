package com.mindspace.appointments.dto;

import jakarta.validation.constraints.Size;

/**
 * Why a session is being cancelled.
 *
 * <p>The reason is genuinely optional here, unlike the practitioner rejecting
 * an application. A patient cancelling a therapy appointment should not have
 * to explain themselves to a form before they are allowed to, and requiring a
 * reason would mean people type "." to get past it - which is worse than a
 * blank field, because it looks like an answer.
 *
 * @param reason free text shown to the other party, or null/blank. Capped so
 *               a cancellation cannot be used to store an essay in a column
 *               that is read on every diary load.
 */
public record CancelAppointmentRequest(
        @Size(max = 500, message = "Please keep the reason under 500 characters.")
        String reason) {
}
