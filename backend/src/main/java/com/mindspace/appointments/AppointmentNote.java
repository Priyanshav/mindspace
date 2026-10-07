package com.mindspace.appointments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * The practitioner's clinical note for one session.
 *
 * <p><b>This is the most sensitive record in the product.</b> Three separate
 * protections apply to it, and none of them is optional:
 *
 * <ol>
 *   <li><b>Encrypted at rest, in the application.</b> The column holds
 *       ciphertext produced by
 *       {@link com.mindspace.common.crypto.FieldEncryptionService}. Disk
 *       encryption alone would not help against a leaked database dump or an
 *       over-broad SELECT, because both hand over already-decrypted data.</li>
 *   <li><b>Only the author can read it.</b> Not the platform's
 *       administrators - the SUPER_ADMIN role deliberately holds no permission
 *       that grants access to clinical notes, and there is no break-glass
 *       override anywhere in the code.</li>
 *   <li><b>Every read is logged.</b> See
 *       {@link AppointmentNoteAccessLog}.</li>
 * </ol>
 *
 * <p>The patient sees the note only if the practitioner deliberately shares it.
 * Clinical notes are working documents; a half-written thought that a patient
 * reads out of context can do real harm.
 */
@Entity
@Table(name = "appointment_notes")
@Getter
@Setter
@NoArgsConstructor
public class AppointmentNote {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID appointmentId;

    @Column(nullable = false, updatable = false)
    private UUID authorUserId;

    /**
     * Ciphertext. Never log this, never put it in a response as-is.
     *
     * <p>The field name says "encrypted" so that anyone reading code that
     * touches it can see immediately that it is not plain text.
     */
    @Column(nullable = false)
    private String bodyEncrypted;

    @Column(nullable = false)
    private boolean sharedWithPatient = false;

    private Instant sharedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();
}
