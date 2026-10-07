package com.mindspace.content;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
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
 * Somebody saved a library item.
 *
 * <p>The pair of ids is the primary key, so favouriting twice is impossible at
 * the database level rather than by remembering to check first.
 */
@Entity
@Table(name = "content_favorites")
@Getter
@Setter
@NoArgsConstructor
public class ContentFavorite {

    @EmbeddedId
    private ContentFavoriteId id;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public ContentFavorite(UUID userId, UUID contentItemId) {
        this.id = new ContentFavoriteId(userId, contentItemId);
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class ContentFavoriteId implements Serializable {

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        @Column(name = "content_item_id", nullable = false)
        private UUID contentItemId;
    }
}
