package com.mindspace.content.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A playlist, with its items when asked for individually.
 *
 * @param id         the playlist id
 * @param name       its name
 * @param visibility PUBLIC or PRIVATE
 * @param itemCount  how many items it holds
 * @param items      the items in order, or null in a list view
 * @param createdAt  when it was made
 */
public record PlaylistResponse(
        UUID id,
        String name,
        String visibility,
        long itemCount,
        List<ContentItemResponse> items,
        Instant createdAt
) {
}
