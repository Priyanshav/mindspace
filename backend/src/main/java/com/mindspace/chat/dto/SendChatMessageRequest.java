package com.mindspace.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A message to the assistant.
 *
 * @param body the user's message
 */
public record SendChatMessageRequest(

        @NotBlank(message = "Please write a message.")
        @Size(max = 4000, message = "Please keep your message under 4000 characters.")
        String body
) {
}
