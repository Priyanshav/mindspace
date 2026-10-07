package com.mindspace.content.dto;

import java.util.List;

/**
 * A page of the library.
 *
 * @param items       this page's items
 * @param availableTags every tag in use, so the filter chips can be drawn
 * @param page        which page this is, zero-based
 * @param hasMore     whether another page exists
 */
public record ContentLibraryPage(
        List<ContentItemResponse> items,
        List<String> availableTags,
        int page,
        boolean hasMore
) {
}
