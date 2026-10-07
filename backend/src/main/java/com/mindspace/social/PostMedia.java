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
import java.util.UUID;

/**
 * Links a post to one of its images, and remembers the order.
 *
 * <p>{@code position} exists because a set has no order and users care about
 * which photo is first. Without it the carousel would shuffle between page
 * loads.
 */
@Entity
@Table(name = "post_media")
@Getter
@Setter
@NoArgsConstructor
public class PostMedia {

    @EmbeddedId
    private PostMediaId id;

    @Column(nullable = false)
    private short position;

    public PostMedia(UUID postId, UUID mediaAssetId, short position) {
        this.id = new PostMediaId(postId, mediaAssetId);
        this.position = position;
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class PostMediaId implements Serializable {

        @Column(name = "post_id", nullable = false)
        private UUID postId;

        @Column(name = "media_asset_id", nullable = false)
        private UUID mediaAssetId;
    }
}
