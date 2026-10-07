package com.mindspace.social.dto;

/**
 * The result of saving or unsaving a post.
 *
 * <p>No count here, unlike likes: how many people saved a post is private.
 * Publishing it would tell an author how many people quietly bookmarked their
 * post about a bad week, which is not information anyone asked to share.
 *
 * @param saved whether the post is in the caller's saved list now
 */
public record SaveToggleResponse(boolean saved) {
}
