package com.mindspace.moderation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    Optional<Report> findByReporterUserIdAndTargetTypeAndTargetId(
            UUID reporterUserId, String targetType, UUID targetId);

    List<Report> findByStatusOrderByCreatedAtAsc(String status);

    List<Report> findByTargetTypeAndTargetIdOrderByCreatedAtDesc(String targetType, UUID targetId);

    long countByStatus(String status);
}
