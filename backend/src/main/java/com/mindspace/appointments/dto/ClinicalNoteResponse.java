package com.mindspace.appointments.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A clinical note, decrypted, for someone entitled to read it.
 *
 * <p>Every response of this type corresponds to a row in
 * {@code appointment_note_access_log}. If you add another way to return note
 * text, add the log write too.
 *
 * @param id               the note id
 * @param appointmentId    the session it belongs to
 * @param body             the decrypted text, or null when this response is a
 *                         metadata-only view. The service builds notes without
 *                         a body by default and only fills it in on the read
 *                         path, after it has checked entitlement and written
 *                         an access-log row. So a client must treat a missing
 *                         body as "not shown to you", never as "the note is
 *                         empty"
 * @param sharedWithPatient whether the patient can see it
 * @param createdAt        when it was written
 * @param updatedAt        when it was last changed
 * @param readCount        how many times it has been opened, shown to the
 *                         practitioner so unexpected access is visible
 */
public record ClinicalNoteResponse(
        UUID id,
        UUID appointmentId,
        String body,
        boolean sharedWithPatient,
        Instant createdAt,
        Instant updatedAt,
        long readCount
) {
}
