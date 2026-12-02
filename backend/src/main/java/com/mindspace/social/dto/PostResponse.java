package com.mindspace.social.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A post as the feed shows it.
 *
 * <p>{@code likedByMe} and {@code savedByMe} are computed for the whole page in
 * one query, not per post. See {@code PostLikeRepository.findLikedTargetIds}.
 *
 * @param id             the post's id
 * @param authorUserId   who wrote it
 * @param authorName     their display name
 * @param authorUsername their handle
 * @param authorAvatarMediaId their avatar, may be null
 * @param authorAvatarUrl     signed image URL for their avatar, may be null
 * @param authorIsPractitioner shows the verified badge in the feed
 * @param caption        the text, or null for an image-only post
 * @param visibility     PUBLIC, FOLLOWERS or PRIVATE
 * @param mediaAssetIds  attached images in display order
 * @param mediaUrls      signed URLs for attached images, in display order
 * @param likeCount      total likes
 * @param commentCount   total comments
 * @param likedByMe      whether the viewer has liked it
 * @param savedByMe      whether the viewer has bookmarked it
 * @param mine           whether the viewer wrote it, so the UI shows edit/delete
 * @param createdAt      when it was posted
 * @param supportSignal  ELEVATED or URGENT when the text suggested distress,
 *                       so the UI can offer support beside the post rather
 *                       than scrolling past it. NONE most of the time.
 */
public record PostResponse(
        UUID id,
        UUID authorUserId,
        String authorName,
        String authorUsername,
        UUID authorAvatarMediaId,
        String authorAvatarUrl,
        boolean authorIsPractitioner,
        String caption,
        String visibility,
        List<UUID> mediaAssetIds,
        List<String> mediaUrls,
        int likeCount,
        int commentCount,
        boolean likedByMe,
        boolean savedByMe,
        boolean mine,
        Instant createdAt,
        String supportSignal
) {
}
