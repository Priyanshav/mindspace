package com.mindspace.social.dto;

/**
 * The result of tapping like.
 *
 * <p>Returns the new count as well as the new state so the client can show the
 * real number instead of adding one to the number it happened to be holding.
 * That matters when two people like the same post within a second of each
 * other: incrementing locally would show 4 to both of them.
 *
 * @param liked     whether the caller likes the post now, after the toggle
 * @param likeCount the post's like count, counted from the likes table rather
 *                  than read back from {@code posts.like_count}. See
 *                  SocialService.toggleLike for why: a {@code @Modifying}
 *                  update does not refresh the entity already in the
 *                  persistence context, so re-reading the post gives a number
 *                  that is always one behind. That was a real bug here.
 */
public record LikeToggleResponse(boolean liked, long likeCount) {
}
