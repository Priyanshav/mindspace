package com.mindspace.content.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One library item, as a client sees it.
 *
 * @param id             the item id
 * @param title          its name
 * @param description    what it is for
 * @param kind           VIDEO or AUDIO
 * @param source         OFFICIAL for platform content, USER for an upload
 * @param uploaderName   who made it
 * @param tags           e.g. sleep, anxiety
 * @param durationSeconds how long, or null if not known yet
 * @param mediaUrl       a signed URL that expires, or null if not playable yet
 * @param ready          false while the file is being processed
 * @param statusMessage  what to show while it is not ready
 * @param favourited     whether the viewer has saved it, false for a guest
 * @param favouriteCount how many people have saved it
 * @param viewCount      how many times it has been played
 * @param moderationStatus PENDING, APPROVED or REJECTED, for the owner's own list
 * @param publishedAt    when it went live, null if it has not
 */
public record ContentItemResponse(
        UUID id,
        String title,
        String description,
        String kind,
        String source,
        String uploaderName,
        List<String> tags,
        Integer durationSeconds,
        String mediaUrl,
        boolean ready,
        String statusMessage,
        boolean favourited,
        long favouriteCount,
        long viewCount,
        String moderationStatus,
        Instant publishedAt
) {
}
