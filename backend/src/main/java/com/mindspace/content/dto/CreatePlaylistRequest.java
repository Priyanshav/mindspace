package com.mindspace.content.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A new playlist.
 *
 * @param name       what to call it
 * @param visibility PUBLIC or PRIVATE; anything else is treated as PRIVATE
 */
public record CreatePlaylistRequest(

        @NotBlank(message = "Please give your playlist a name.")
        @Size(max = 120, message = "Please keep the name under 120 characters.")
        String name,

        String visibility
) {
}
