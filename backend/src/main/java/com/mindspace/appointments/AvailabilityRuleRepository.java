package com.mindspace.appointments;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AvailabilityRuleRepository extends JpaRepository<AvailabilityRule, UUID> {

    List<AvailabilityRule> findByPsychiatristProfileIdOrderByDayOfWeekAscStartTimeAsc(
            UUID psychiatristProfileId);

    void deleteByPsychiatristProfileId(UUID psychiatristProfileId);
}
