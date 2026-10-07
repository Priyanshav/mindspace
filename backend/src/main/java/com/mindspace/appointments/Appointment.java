package com.mindspace.appointments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One booked session.
 *
 * <p><b>Times are {@link Instant}s, always.</b> A session exists at one moment
 * in time; the patient in Kolkata and the practitioner in Berlin are looking at
 * the same moment with different clock faces on it. Storing a wall-clock time
 * plus a timezone would mean every read had to reconstruct the moment, and one
 * missed conversion puts somebody in an empty video call.
 *
 * <p><b>Double booking is prevented by the database, not by this class.</b>
 * Migration V11 puts a PostgreSQL exclusion constraint on
 * (practitioner, time range) for the statuses that occupy a slot. Checking in
 * Java first is still worth doing for the friendly error, but the check alone
 * would lose a race between two patients booking the same slot in the same
 * second, and that race happens for real on a popular practitioner.
 */
@Entity
@Table(name = "appointments")
@Getter
@Setter
@NoArgsConstructor
public class Appointment {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID psychiatristProfileId;

    @Column(nullable = false, updatable = false)
    private UUID patientUserId;

    @Column(nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private AppointmentStatus status = AppointmentStatus.REQUESTED;

    /**
     * The video room, generated once when the booking is confirmed.
     *
     * <p>Stored rather than derived from the id, so that the link a patient
     * saved in their calendar keeps working even if the way we build room names
     * changes later.
     */
    @Column(length = 80)
    private String videoRoomName;

    /** Copied from the practitioner's rate at booking time, in the smallest
     *  currency unit. Copied rather than looked up so that a later price change
     *  does not silently rewrite what somebody already agreed to pay. */
    @Column(nullable = false)
    private int priceCents = 0;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    /** What the patient wants to talk about. Optional, and often the most
     *  useful thing in the record. */
    @Column(length = 1000)
    private String patientNote;

    private UUID cancelledByUserId;

    private String cancellationReason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** True if this session is still going to happen. */
    public boolean isActive() {
        return status == AppointmentStatus.REQUESTED || status == AppointmentStatus.CONFIRMED;
    }
}
