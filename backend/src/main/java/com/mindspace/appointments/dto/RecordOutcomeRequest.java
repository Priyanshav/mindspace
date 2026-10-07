package com.mindspace.appointments.dto;

import jakarta.validation.constraints.NotNull;

/**
 * "Did the patient turn up?"
 *
 * <p>THIS RECORD FIXES A REAL BUG, and the reason is worth reading before
 * anyone simplifies it.
 *
 * <p>The endpoint used to take an untyped {@code Map<String, Boolean>} and do:
 *
 * <pre>boolean attended = Boolean.TRUE.equals(body.get("patientAttended"));</pre>
 *
 * <p>That looks defensive. It is the opposite. If a client sent
 * {@code {"attended": true}} - the key misspelled, or renamed by a later
 * refactor on one side only - {@code get} returns null, {@code equals} returns
 * false, and the platform records a NO-SHOW for a session the patient
 * attended. No error, no warning, no way for anyone to notice. A no-show goes
 * on the patient's record and may affect what they are charged.
 *
 * <p>Silently defaulting a missing field to the more damaging of two values is
 * the worst possible choice. So:
 *
 * <p>{@code Boolean}, not {@code boolean}. A primitive would be deserialised
 * as false when the field is absent, which is the exact bug again in a new
 * costume. The boxed type lets a missing field arrive as null, and
 * {@code @NotNull} then turns it into a 400 that names the field. The caller
 * has to say which one they mean.
 *
 * @param patientAttended true if the patient attended, false for a no-show.
 *                        Required - there is no sensible default.
 */
public record RecordOutcomeRequest(
        @NotNull(message = "Please say whether the patient attended.")
        Boolean patientAttended) {
}
