package com.mindspace.appointments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface AvailabilityExceptionRepository
        extends JpaRepository<AvailabilityException, UUID> {

    List<AvailabilityException> findByPsychiatristProfileIdAndExceptionDateBetween(
            UUID psychiatristProfileId, LocalDate fromDate, LocalDate toDate);
}
