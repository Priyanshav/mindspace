package com.mindspace.moderation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ModerationActionRepository extends JpaRepository<ModerationAction, UUID> {

    List<ModerationAction> findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
            String targetType, UUID targetId);

    List<ModerationAction> findTop50ByOrderByCreatedAtDesc();
}
