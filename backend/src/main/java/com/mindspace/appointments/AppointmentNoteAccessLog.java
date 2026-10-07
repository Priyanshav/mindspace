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
 * A record that somebody opened a clinical note.
 *
 * <p>Separate from the general audit log on purpose. This is the table you hand
 * to a patient, a regulator, or a lawyer when the question is "who read my
 * notes and when?", and it needs to be short, complete, and easy to query
 * without wading through every login event on the platform.
 *
 * <p>Written on <b>every</b> read, including the practitioner reading their own
 * note. Logging only the surprising accesses would mean deciding in advance
 * which accesses are surprising.
 */
@Entity
@Table(name = "appointment_note_access_log")
@Getter
@Setter
@NoArgsConstructor
public class AppointmentNoteAccessLog {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID appointmentNoteId;

    @Column(nullable = false, updatable = false)
    private UUID viewerUserId;

    @Column(nullable = false, updatable = false)
    private Instant viewedAt = Instant.now();

    @Column(length = 45)
    private String ipAddress;
}
