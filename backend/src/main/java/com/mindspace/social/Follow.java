package com.mindspace.social;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * "This account follows that account."
 *
 * <p>The primary key is the pair itself, not a generated id. That is what makes
 * following someone twice impossible at the database level rather than
 * something the service has to remember to check.
 *
 * <p>The table also carries {@code CHECK (follower <> followee)}, so nobody can
 * follow themselves - which sounds harmless until it puts your own posts in
 * your "following" feed twice.
 */
@Entity
@Table(name = "follows")
@Getter
@Setter
@NoArgsConstructor
public class Follow {

    @EmbeddedId
    private FollowId id;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Follow(UUID followerUserId, UUID followeeUserId) {
        this.id = new FollowId(followerUserId, followeeUserId);
    }

    /**
     * The composite key.
     *
     * <p>JPA requires the key class to have a no-argument constructor and value
     * equality, which is why this is a small class with Lombok rather than a
     * record - records have no no-argument constructor.
     */
    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class FollowId implements Serializable {

        @Column(name = "follower_user_id", nullable = false)
        private UUID followerUserId;

        @Column(name = "followee_user_id", nullable = false)
        private UUID followeeUserId;
    }
}
