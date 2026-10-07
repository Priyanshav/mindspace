package com.mindspace.moderation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ModerationFlagRepository extends JpaRepository<ModerationFlag, UUID> {

    /**
     * The open queue, oldest first.
     *
     * <p>Oldest first, deliberately. Newest-first queues mean the busiest days
     * bury the oldest reports forever, and the report nobody ever got to is
     * exactly the one that mattered.
     */
    List<ModerationFlag> findByResolvedAtIsNullOrderByCreatedAtAsc();

    List<ModerationFlag> findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
            String targetType, UUID targetId);

    long countByResolvedAtIsNull();
}
