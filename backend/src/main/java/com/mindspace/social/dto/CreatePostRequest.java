package com.mindspace.social.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * A new post.
 *
 * @param caption      the text; may be empty if there is media
 * @param visibility   PUBLIC, FOLLOWERS or PRIVATE
 * @param mediaAssetIds already-uploaded images, in the order to show them
 */
public record CreatePostRequest(

        @Size(max = 2200, message = "Please keep your post under 2200 characters.")
        String caption,

        @NotNull(message = "Please choose who can see this.")
        String visibility,

        @Size(max = 9, message = "You can attach up to 9 images.")
        List<UUID> mediaAssetIds
) {
}
