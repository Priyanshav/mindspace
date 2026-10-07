package com.mindspace.chat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SafetyEventRepository extends JpaRepository<SafetyEvent, UUID> {

    /** The unreviewed queue, most serious and most recent first. */
    List<SafetyEvent> findByReviewedAtIsNullOrderBySeverityAscDetectedAtDesc();

    List<SafetyEvent> findByUserIdOrderByDetectedAtDesc(UUID userId);

    long countByReviewedAtIsNull();
}
