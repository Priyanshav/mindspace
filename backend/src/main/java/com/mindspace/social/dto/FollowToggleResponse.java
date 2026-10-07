package com.mindspace.social.dto;

/**
 * The result of following or unfollowing someone.
 *
 * @param following     whether the caller follows them now, after the toggle
 * @param followerCount their follower count after the change, so the profile
 *                      screen can show the real number rather than adjusting
 *                      its own copy by one
 */
public record FollowToggleResponse(boolean following, long followerCount) {
}
