package com.mindspace.content;

import com.mindspace.social.ModerationStatus;
import com.mindspace.social.PostVisibility;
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
 * One video or audio track in the library.
 *
 * <p>Platform-curated content and user uploads are the same table, separated by
 * {@code source}. See migration V16 for why: the player, playlists, favourites
 * and streaming are identical for both, and the only real difference is who may
 * publish - which is a permission, not a schema.
 *
 * <p>{@code moderationStatus} defaults to PENDING here, the opposite of
 * {@link com.mindspace.social.Post}. A post appearing instantly matters,
 * because a delay between writing something difficult and seeing it appear
 * reads as rejection. A video does not have that problem, and an unreviewed
 * video in a library people browse for comfort is a much worse risk than a
 * slightly slow upload.
 */
@Entity
@Table(name = "content_items")
@Getter
@Setter
@NoArgsConstructor
public class ContentItem {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 2000)
    private String description;

    /** VIDEO or AUDIO. */
    @Column(nullable = false, length = 10)
    private String kind;

    /** OFFICIAL or USER. */
    @Column(nullable = false, length = 10)
    private String source;

    @Column(nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(nullable = false)
    private UUID mediaAssetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private PostVisibility visibility = PostVisibility.PUBLIC;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ModerationStatus moderationStatus = ModerationStatus.PENDING;

    private Instant publishedAt;

    private Integer durationSeconds;

    @Column(nullable = false)
    private long viewCount = 0;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    private Instant deletedAt;

    /** True only for an item that belongs in the public library. */
    public boolean isPublished() {
        return deletedAt == null
                && moderationStatus == ModerationStatus.APPROVED
                && publishedAt != null;
    }
}
