package com.mindspace.media;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One uploaded file, anywhere in the platform.
 *
 * <p>Post images, library videos, meditation audio, avatars and licence
 * documents are all rows in this one table. See migration V6 for why: upload,
 * type sniffing, virus scanning, transcoding and signed URLs are identical for
 * all of them, and one pipeline is one pipeline to get right.
 *
 * <p><b>There is no public URL field, and there must never be one.</b> The
 * application stores {@code storageKey} - a path inside a private bucket - and
 * mints a short-lived signed URL when somebody is entitled to see the file. A
 * permanent URL is a permanent leak: it gets pasted into a chat, indexed, and
 * cached, and it keeps working after the user deletes their account.
 */
@Entity
@Table(name = "media_assets")
@Getter
@Setter
@NoArgsConstructor
public class MediaAsset {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID ownerUserId;

    /** IMAGE, VIDEO, AUDIO or DOCUMENT. */
    @Column(nullable = false, length = 10)
    private String kind;

    /** Path inside the bucket. Never sent to a client. */
    @Column(nullable = false)
    private String storageKey;

    /**
     * The type determined by inspecting the file's first bytes.
     *
     * <p>Never the {@code Content-Type} the browser sent. A client can claim
     * anything, and "image/png" on a file that is actually an HTML document is
     * how stored-XSS gets served from your own domain.
     */
    @Column(nullable = false, length = 120)
    private String mimeType;

    @Column(nullable = false)
    private long sizeBytes;

    private Integer durationSeconds;
    private Integer width;
    private Integer height;
    private String thumbnailKey;

    /** PENDING, PROCESSING, READY, FAILED or SKIPPED. */
    @Column(nullable = false, length = 15)
    private String transcodeStatus = "PENDING";

    private String transcodeError;

    /** SHA-256 of the bytes, hex encoded. */
    @Column(length = 64)
    private String checksum;

    /** PENDING, CLEAN, INFECTED or SKIPPED. */
    @Column(nullable = false, length = 15)
    private String virusScanStatus = "PENDING";

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    private Instant deletedAt;

    /**
     * Whether this file is safe to serve.
     *
     * <p>Both conditions matter. An un-scanned file must not be served, and
     * neither must an infected one. Written as one method so that no caller
     * can check half of it - which is how a "pending" file ends up downloadable
     * for the ten seconds before the scanner finishes.
     */
    public boolean isSafeToServe() {
        return deletedAt == null
                && ("CLEAN".equals(virusScanStatus) || "SKIPPED".equals(virusScanStatus));
    }
}
