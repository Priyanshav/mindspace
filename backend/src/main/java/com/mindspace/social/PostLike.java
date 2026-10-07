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
 * One like, on either a post or a comment.
 *
 * <p>Named {@code PostLike} rather than {@code Like} because {@code Like} is a
 * SQL keyword and a JPQL one, and a class with that name produces confusing
 * errors in queries. The table is still {@code likes}.
 *
 * <p>The unique constraint on (user, target type, target id) is what makes
 * "like" idempotent. Without it, a double-tap or a retried request would count
 * twice, and the counter on the post would drift away from reality with no way
 * to tell it had.
 */
@Entity
@Table(name = "likes")
@Getter
@Setter
@NoArgsConstructor
public class PostLike {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LikeTargetType targetType;

    @Column(nullable = false, updatable = false)
    private UUID targetId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
