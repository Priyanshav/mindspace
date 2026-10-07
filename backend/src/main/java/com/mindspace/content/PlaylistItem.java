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

/** One item in one playlist, at one position. */
@Entity
@Table(name = "playlist_items")
@Getter
@Setter
@NoArgsConstructor
public class PlaylistItem {

    @EmbeddedId
    private PlaylistItemId id;

    /**
     * Where it sits in the list.
     *
     * <p>A stored position rather than "sorted by when it was added", because a
     * playlist is something people reorder, and the order is the point of a
     * playlist.
     */
    @Column(nullable = false)
    private short position;

    @Column(nullable = false, updatable = false)
    private Instant addedAt = Instant.now();

    public PlaylistItem(UUID playlistId, UUID contentItemId, short position) {
        this.id = new PlaylistItemId(playlistId, contentItemId);
        this.position = position;
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PlaylistItemId implements Serializable {

        @Column(name = "playlist_id", nullable = false)
        private UUID playlistId;

        @Column(name = "content_item_id", nullable = false)
        private UUID contentItemId;
    }
}
