package com.mindspace.appointments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AppointmentNoteAccessLogRepository
        extends JpaRepository<AppointmentNoteAccessLog, UUID> {

    List<AppointmentNoteAccessLog> findByAppointmentNoteIdOrderByViewedAtDesc(UUID noteId);
}
