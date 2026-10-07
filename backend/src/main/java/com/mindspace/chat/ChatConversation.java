package com.mindspace.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One thread of chatbot conversation.
 *
 * <p>{@code clearedAt} rather than deleting the rows. When a user clears their
 * chat, everything before that moment stops being sent to the model and stops
 * being shown - but the messages remain for the safety review process, because
 * a conversation that raised a crisis flag must not be erasable by the person
 * who raised it. That is a real tension, and it is resolved in favour of safety
 * deliberately. It is stated plainly in the privacy notice rather than hidden.
 */
@Entity
@Table(name = "chat_conversations")
@Getter
@Setter
@NoArgsConstructor
public class ChatConversation {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private Instant startedAt = Instant.now();

    private Instant lastMessageAt;

    /** Set when the user clears the thread. Messages before this are hidden. */
    private Instant clearedAt;
}
