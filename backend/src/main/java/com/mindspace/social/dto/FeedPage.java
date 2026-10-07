package com.mindspace.social.dto;

import java.util.List;

/**
 * One page of a feed.
 *
 * <p>A deliberately small wrapper rather than returning Spring's {@code Page}
 * directly. Spring's page object serialises to a large, unstable JSON shape
 * that has changed between Spring versions and includes internals the frontend
 * has no use for. This has the four things a "load more" button needs.
 *
 * @param posts       the posts on this page
 * @param page        zero-based page number
 * @param totalPages  how many pages there are
 * @param hasMore     whether there is another page after this one
 */
public record FeedPage(
        List<PostResponse> posts,
        int page,
        int totalPages,
        boolean hasMore
) {
}
