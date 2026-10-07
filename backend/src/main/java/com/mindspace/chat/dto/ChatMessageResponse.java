package com.mindspace.chat.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One message in the thread, decrypted for its owner.
 *
 * @param id        the message id
 * @param role      USER or ASSISTANT
 * @param body      the decrypted text
 * @param createdAt when it was sent
 */
public record ChatMessageResponse(
        UUID id,
        String role,
        String body,
        Instant createdAt
) {
}
