package com.mindspace.appointments;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {

    /** A patient's bookings, soonest first. */
    List<Appointment> findByPatientUserIdOrderByStartsAtDesc(UUID patientUserId);

    /** A practitioner's diary, soonest first. */
    List<Appointment> findByPsychiatristProfileIdOrderByStartsAtAsc(UUID psychiatristProfileId);

    /**
     * Bookings in a window that occupy a slot.
     *
     * <p>Used to grey out taken slots on the booking calendar. The status list
     * is passed in rather than hardcoded so it can be kept next to
     * {@link AppointmentStatus#OCCUPYING_A_SLOT}, which is the one place that
     * knowledge lives.
     */
    @Query("""
           SELECT a FROM Appointment a
            WHERE a.psychiatristProfileId = :profileId
              AND a.status IN :statuses
              AND a.startsAt < :windowEnd
              AND a.endsAt > :windowStart
            ORDER BY a.startsAt
           """)
    List<Appointment> findOccupyingSlots(@Param("profileId") UUID psychiatristProfileId,
                                         @Param("statuses") Collection<AppointmentStatus> statuses,
                                         @Param("windowStart") Instant windowStart,
                                         @Param("windowEnd") Instant windowEnd);

    /** The patient's next confirmed session, for the dashboard. */
    @Query("""
           SELECT a FROM Appointment a
            WHERE a.patientUserId = :patientUserId
              AND a.status = com.mindspace.appointments.AppointmentStatus.CONFIRMED
              AND a.startsAt > :now
            ORDER BY a.startsAt ASC
           """)
    List<Appointment> findUpcomingForPatient(@Param("patientUserId") UUID patientUserId,
                                             @Param("now") Instant now);

    long countByPsychiatristProfileIdAndStatus(UUID psychiatristProfileId, AppointmentStatus status);
}
