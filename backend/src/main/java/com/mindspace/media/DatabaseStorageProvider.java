package com.mindspace.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Stores uploaded media bytes in PostgreSQL ({@code media_blobs}) and serves
 * them via HMAC-signed URLs through {@link MediaController}.
 *
 * <p>Used in zero-cost staging/portfolio deployments when external S3/R2 object
 * storage is not configured, ensuring uploaded photos and demo feed assets
 * survive ephemeral container restarts or free-tier sleep cycles.
 */
public class DatabaseStorageProvider extends AbstractSignedUrlStorageProvider {

    private static final Logger log = LoggerFactory.getLogger(DatabaseStorageProvider.class);

    private final JdbcTemplate jdbcTemplate;

    public DatabaseStorageProvider(JdbcTemplate jdbcTemplate, String signingSecret, String publicBaseUrl) {
        super(signingSecret, publicBaseUrl);
        this.jdbcTemplate = jdbcTemplate;
        log.info("Media uploads are persisted in PostgreSQL (media_blobs) with signed URLs via {}",
                publicBaseUrl());
    }

    @Override
    public void store(String storageKey, byte[] bytes, String mimeType) {
        jdbcTemplate.update(
                """
                INSERT INTO media_blobs (storage_key, mime_type, data)
                VALUES (?, ?, ?)
                ON CONFLICT (storage_key) DO UPDATE
                  SET mime_type = EXCLUDED.mime_type,
                      data      = EXCLUDED.data
                """,
                storageKey, mimeType, bytes);
    }

    @Override
    public void delete(String storageKey) {
        try {
            jdbcTemplate.update("DELETE FROM media_blobs WHERE storage_key = ?", storageKey);
        } catch (Exception ex) {
            log.error("Could not delete database media blob {}", storageKey, ex);
        }
    }

    @Override
    public byte[] read(String storageKey) {
        return jdbcTemplate.queryForObject(
                "SELECT data FROM media_blobs WHERE storage_key = ?",
                (rs, rowNum) -> rs.getBytes("data"),
                storageKey);
    }

    @Override
    public String providerName() {
        return "PostgreSQL media_blobs (signed URLs via " + publicBaseUrl() + ")";
    }
}
