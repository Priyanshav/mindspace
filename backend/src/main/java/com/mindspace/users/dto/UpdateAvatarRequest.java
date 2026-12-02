package com.mindspace.users.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Sets the signed-in user's profile photo.
 *
 * @param mediaAssetId an image asset previously uploaded via POST /api/media
 */
public record UpdateAvatarRequest(
        @NotNull(message = "Choose a photo to save.")
        UUID mediaAssetId
) {
}
