package com.mindspace.social;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A reply on a post, or a reply to another reply.
 *
 * <p>{@code parentCommentId} allows one level of nesting. The API does not stop
 * you nesting deeper, but the UI only renders two levels, because deeply
 * threaded arguments are the opposite of what this feed is for.
 */
@Entity
@Table(name = "comments")
@Getter
@Setter
@NoArgsConstructor
public class Comment {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID postId;

    @Column(nullable = false, updatable = false)
    private UUID authorUserId;

    /** Null for a top-level comment. */
    private UUID parentCommentId;

    @Column(nullable = false, length = 1000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ModerationStatus moderationStatus = ModerationStatus.APPROVED;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    private Instant deletedAt;
}
