package com.mindspace.content.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Adding something to the library.
 *
 * @param title        what to call it
 * @param description  what it helps with
 * @param mediaAssetId the already-uploaded file
 * @param tags         up to eight tags
 */
public record CreateContentRequest(

        @NotBlank(message = "Please give this a title.")
        @Size(max = 200, message = "Please keep the title under 200 characters.")
        String title,

        @Size(max = 2000, message = "Please keep the description under 2000 characters.")
        String description,

        @NotNull(message = "Please upload a file first.")
        UUID mediaAssetId,

        /*
         * Capped at eight.
         *
         * Without a cap, somebody adds forty tags so their upload shows under
         * every filter, and the tag chips stop being useful for everybody else.
         * Eight is more than any honest item needs.
         */
        @Size(max = 8, message = "Please use no more than eight tags.")
        List<String> tags
) {
}
