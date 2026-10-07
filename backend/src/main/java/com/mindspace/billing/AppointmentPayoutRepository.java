package com.mindspace.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentPayoutRepository extends JpaRepository<AppointmentPayout, UUID> {

    /**
     * Whether this appointment has already been accounted for.
     *
     * <p>Checked before creating a payout, because an appointment can be
     * marked completed more than once - a mis-click, a retried request - and
     * paying a practitioner twice for one session is a mistake you find out
     * about from your accountant.
     */
    Optional<AppointmentPayout> findByAppointmentId(UUID appointmentId);

    List<AppointmentPayout> findByPsychiatristProfileIdOrderByCreatedAtDesc(UUID psychiatristProfileId);

    List<AppointmentPayout> findByStatusOrderByCreatedAtAsc(String status);
}
