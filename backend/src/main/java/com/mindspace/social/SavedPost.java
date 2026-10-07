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
 * A post someone bookmarked to come back to.
 *
 * <p>Same composite-key approach as {@link Follow}: the pair is the key, so
 * saving twice is impossible rather than merely discouraged.
 */
@Entity
@Table(name = "saves")
@Getter
@Setter
@NoArgsConstructor
public class SavedPost {

    @EmbeddedId
    private SavedPostId id;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public SavedPost(UUID userId, UUID postId) {
        this.id = new SavedPostId(userId, postId);
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class SavedPostId implements Serializable {

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        @Column(name = "post_id", nullable = false)
        private UUID postId;
    }
}
