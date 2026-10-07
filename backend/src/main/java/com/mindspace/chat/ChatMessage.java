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
 * One message, encrypted at rest.
 *
 * <p>Chatbot conversations on this platform are people describing panic
 * attacks, medication and relationships. They get the same treatment as
 * clinical notes: encrypted in the application before they reach the database,
 * so a stolen dump or an over-broad query returns ciphertext.
 */
@Entity
@Table(name = "chat_messages")
@Getter
@Setter
@NoArgsConstructor
public class ChatMessage {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID conversationId;

    /** USER or ASSISTANT. */
    @Column(nullable = false, length = 10)
    private String role;

    /** Ciphertext. Never log this. */
    @Column(nullable = false)
    private String bodyEncrypted;

    /** Roughly how much the message cost, for the usage screen. */
    private Integer tokenCount;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
