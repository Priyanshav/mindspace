package com.mindspace.notifications;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    /** Powers the number on the bell icon. Backed by a partial index. */
    long countByUserIdAndReadAtIsNull(UUID userId);

    /**
     * Marks everything unread as read, in one statement.
     *
     * <p>{@code readAt IS NULL} in the WHERE clause matters: without it, a
     * second "mark all read" would rewrite the timestamps on notifications the
     * user read last week, and "when did I first see this?" would stop being
     * answerable.
     */
    @Modifying
    @Query("""
           UPDATE Notification n
              SET n.readAt = :readAt
            WHERE n.userId = :userId
              AND n.readAt IS NULL
           """)
    int markAllReadForUser(@Param("userId") UUID userId, @Param("readAt") Instant readAt);
}
