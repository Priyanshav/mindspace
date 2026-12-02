package com.mindspace.social;

import com.mindspace.media.MediaStorageProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Seeds sample community posts paired with HD mental-health artwork in dev and
 * staging.
 *
 * <p>Runs via {@link ApplicationRunner} rather than SQL alone so that the image
 * bytes are written into whichever {@link MediaStorageProvider} is active
 * (local disk, MinIO, or S3), making signed URLs work immediately on startup.
 */
@Component
@Profile({"dev", "staging"})
public class DemoPostMediaSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoPostMediaSeeder.class);

    private record DemoPostSpec(
            UUID postId,
            UUID assetId,
            UUID authorUserId,
            String filename,
            String caption,
            int hoursAgo
    ) {
    }

    private static final List<DemoPostSpec> DEMO_POSTS = List.of(
            new DemoPostSpec(
                    UUID.fromString("d3000000-0000-4000-a000-000000000001"),
                    UUID.fromString("d4000000-0000-4000-a000-000000000001"),
                    UUID.fromString("d0000000-0000-4000-a000-000000000005"),
                    "breathe-sunrise.jpg",
                    "When everything feels loud at once, narrow your focus to the next ten minutes. "
                            + "One slow breath, one glass of water, one step at a time.",
                    6
            ),
            new DemoPostSpec(
                    UUID.fromString("d3000000-0000-4000-a000-000000000002"),
                    UUID.fromString("d4000000-0000-4000-a000-000000000006"),
                    UUID.fromString("d0000000-0000-4000-a000-000000000006"),
                    "rest-healing.jpg",
                    "You do not have to earn rest by burning out first. "
                            + "Stepping away from the screen for twenty quiet minutes is part of taking care of your mind.",
                    4
            ),
            new DemoPostSpec(
                    UUID.fromString("d3000000-0000-4000-a000-000000000003"),
                    UUID.fromString("d4000000-0000-4000-a000-000000000007"),
                    UUID.fromString("d0000000-0000-4000-a000-000000000007"),
                    "small-progress.jpg",
                    "Recovery is rarely a straight line. Answering one message, stepping outside for five minutes, "
                            + "or logging a rough day still counts as moving forward.",
                    2
            ),
            new DemoPostSpec(
                    UUID.fromString("d3000000-0000-4000-a000-000000000004"),
                    UUID.fromString("d4000000-0000-4000-a000-000000000008"),
                    UUID.fromString("d0000000-0000-4000-a000-000000000001"),
                    "carry-alone.jpg",
                    "A gentle reminder that asking for support - from a friend, the community, or a clinician - "
                            + "is a sign of strength, not weakness.",
                    1
            )
    );

    private final JdbcTemplate jdbcTemplate;
    private final MediaStorageProvider storageProvider;

    public DemoPostMediaSeeder(JdbcTemplate jdbcTemplate, MediaStorageProvider storageProvider) {
        this.jdbcTemplate = jdbcTemplate;
        this.storageProvider = storageProvider;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (DemoPostSpec spec : DEMO_POSTS) {
            seedOne(spec);
        }
    }

    private void seedOne(DemoPostSpec spec) {
        Integer authorExists = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM users WHERE id = ? AND deleted_at IS NULL",
                Integer.class, spec.authorUserId());
        if (authorExists == null || authorExists == 0) {
            return;
        }

        ClassPathResource resource = new ClassPathResource("db/demo/media/" + spec.filename());
        if (!resource.exists()) {
            log.warn("Demo post image missing on classpath: {}", resource.getPath());
            return;
        }

        byte[] bytes;
        try {
            bytes = resource.getContentAsByteArray();
        } catch (IOException ex) {
            log.warn("Could not read demo post image {}: {}", spec.filename(), ex.getMessage());
            return;
        }

        String storageKey = "demo/posts/" + spec.filename();
        storageProvider.store(storageKey, bytes, "image/jpeg");

        jdbcTemplate.update("""
                INSERT INTO media_assets (
                    id, owner_user_id, kind, storage_key, mime_type, size_bytes,
                    transcode_status, checksum, virus_scan_status
                )
                VALUES (?, ?, 'IMAGE', ?, 'image/jpeg', ?, 'READY', ?, 'SKIPPED')
                ON CONFLICT (id) DO NOTHING
                """,
                spec.assetId(),
                spec.authorUserId(),
                storageKey,
                bytes.length,
                sha256Hex(bytes));

        jdbcTemplate.update("""
                INSERT INTO posts (
                    id, author_user_id, caption, visibility, moderation_status, created_at
                )
                VALUES (?, ?, ?, 'PUBLIC', 'APPROVED', now() - make_interval(hours => ?))
                ON CONFLICT (id) DO NOTHING
                """,
                spec.postId(),
                spec.authorUserId(),
                spec.caption(),
                spec.hoursAgo());

        jdbcTemplate.update("""
                INSERT INTO post_media (post_id, media_asset_id, position)
                VALUES (?, ?, 0)
                ON CONFLICT (post_id, media_asset_id) DO NOTHING
                """,
                spec.postId(),
                spec.assetId());
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
