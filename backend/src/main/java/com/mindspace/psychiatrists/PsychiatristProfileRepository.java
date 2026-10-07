package com.mindspace.psychiatrists;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PsychiatristProfileRepository extends JpaRepository<PsychiatristProfile, UUID> {

    Optional<PsychiatristProfile> findByUserId(UUID userId);

    /** The public directory. Only approved practitioners, never applicants. */
    Page<PsychiatristProfile> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    /** The admin review queue, oldest application first so nobody is forgotten. */
    List<PsychiatristProfile> findByVerificationStatusOrderByCreatedAtAsc(VerificationStatus status);

    long countByVerificationStatus(VerificationStatus status);
}
