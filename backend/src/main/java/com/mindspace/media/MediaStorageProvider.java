package com.mindspace.media;

import java.time.Duration;

/**
 * Where uploaded files actually live.
 *
 * <p>An interface with two implementations, for the same reason as
 * {@link com.mindspace.common.ai.AiChatProvider}: local development must not
 * require an account with anybody.
 *
 * <ul>
 *   <li>{@link LocalFilesystemStorageProvider} - a folder on disk. The default,
 *       so a fresh checkout can upload a photo immediately.</li>
 *   <li>{@link S3CompatibleStorageProvider} - Cloudflare R2 in production, or
 *       MinIO if you want to test the real path locally.</li>
 * </ul>
 *
 * <p>Note the shape of {@link #signedUrlFor}: the caller asks for a URL that
 * expires, and there is no method that returns a permanent one. That is
 * deliberate. If a permanent URL were available, somebody would use it for
 * convenience, and a mental health platform would be serving people's uploads
 * from links that never stop working.
 */
public interface MediaStorageProvider {

    /**
     * Stores bytes at a key.
     *
     * @param storageKey path inside the bucket or folder, e.g.
     *                   "posts/2026/02/&lt;uuid&gt;.jpg"
     * @param bytes      the file
     * @param mimeType   the type we determined by inspection, not the type the
     *                   browser claimed
     */
    void store(String storageKey, byte[] bytes, String mimeType);

    /**
     * A URL that works for a limited time and then stops.
     *
     * @param storageKey what to serve
     * @param validFor   how long the link should work
     */
    String signedUrlFor(String storageKey, Duration validFor);

    /** Removes the file. Must not throw if it is already gone. */
    void delete(String storageKey);

    /** Shown at startup and in the admin panel, so the live setup is never a guess. */
    String providerName();
}
