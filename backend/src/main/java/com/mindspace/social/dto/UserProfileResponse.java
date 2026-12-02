package com.mindspace.social.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone's public profile.
 *
 * <p>Carries no email address and no mood data. A profile page is visible to
 * anyone signed in, so anything sensitive that appeared here would effectively
 * be public.
 *
 * @param userId          the user's id
 * @param username        their handle
 * @param displayName     their name
 * @param bio             their self-description, may be null
 * @param avatarMediaId   their avatar, may be null
 * @param avatarUrl       signed image URL for their avatar, may be null
 * @param isPractitioner  whether to show the verified practitioner badge
 * @param psychiatristProfileId their practitioner profile, or null if they are
 *                        not a verified practitioner. Note this is null for a
 *                        practitioner whose application is still pending, not
 *                        only for ordinary users
 * @param postCount       how many posts they have
 * @param followerCount   how many people follow them
 * @param followingCount  how many people they follow
 * @param followedByMe    whether the viewer follows them
 * @param mine            whether this is the viewer's own profile
 * @param joinedAt        when they signed up
 */
public record UserProfileResponse(
        UUID userId,
        String username,
        String displayName,
        String bio,
        UUID avatarMediaId,
        String avatarUrl,
        boolean isPractitioner,
        UUID psychiatristProfileId,
        long postCount,
        long followerCount,
        long followingCount,
        boolean followedByMe,
        boolean mine,
        Instant joinedAt
) {
}
