package com.mindspace.appointments.dto;

import jakarta.validation.constraints.Size;

/**
 * Why a practitioner is declining a booking request.
 *
 * <p>Optional, deliberately. A practitioner declining a slot is often doing so
 * for a reason they should not write down - they already treat a member of the
 * patient's family, say - and forcing a text box would push that into a field
 * the patient can read.
 *
 * @param reason free text shown to the patient, or null/blank
 */
public record RejectAppointmentRequest(
        @Size(max = 500, message = "Please keep the reason under 500 characters.")
        String reason) {
}
