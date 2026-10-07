package com.mindspace.media.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * An uploaded file, as a client sees it.
 *
 * <p>Note that {@code url} is a link that expires, and that there is no
 * storage key here. A client never learns where a file really lives, so it can
 * never construct its own URL and never gets one that keeps working.
 *
 * @param id            the asset id, which is what other records reference
 * @param kind          IMAGE, VIDEO, AUDIO or DOCUMENT
 * @param mimeType      the type we determined by inspecting the bytes
 * @param sizeBytes     how big it is
 * @param url           a signed URL, or null while the file is not yet safe to serve
 * @param ready         false while the file is still being scanned or transcoded
 * @param statusMessage what to show the user while it is not ready
 * @param createdAt     when it was uploaded
 */
public record MediaAssetResponse(
        UUID id,
        String kind,
        String mimeType,
        long sizeBytes,
        String url,
        boolean ready,
        String statusMessage,
        Instant createdAt
) {
}
