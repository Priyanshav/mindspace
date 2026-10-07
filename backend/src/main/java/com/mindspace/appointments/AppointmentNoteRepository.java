package com.mindspace.appointments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppointmentNoteRepository extends JpaRepository<AppointmentNote, UUID> {

    /** One note per appointment, enforced by a unique constraint. */
    Optional<AppointmentNote> findByAppointmentId(UUID appointmentId);
}
