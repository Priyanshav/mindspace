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
 * A record that something a user wrote suggested they may be in crisis.
 *
 * <p><b>What this row does not contain: what they wrote.</b> Only where it came
 * from, how serious it looked, and what the system did about it. A safety
 * queue is read by staff, and copying the text of somebody's worst moment into
 * an operational table would create a second, less protected copy of it. Anyone
 * who genuinely needs the words has to go through the audited path.
 *
 * <p>{@code actionTaken} is not null, so every event says what happened - "crisis
 * resources shown", "moderator notified". An event with no action recorded is
 * indistinguishable from one nobody handled.
 */
@Entity
@Table(name = "safety_events")
@Getter
@Setter
@NoArgsConstructor
public class SafetyEvent {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    /** CHATBOT, POST, COMMENT, MOOD_ENTRY or MOOD_TREND. */
    @Column(nullable = false, length = 20)
    private String source;

    /** LOW, MEDIUM or HIGH. */
    @Column(nullable = false, length = 10)
    private String severity;

    @Column(nullable = false, length = 60)
    private String actionTaken;

    @Column(nullable = false, updatable = false)
    private Instant detectedAt = Instant.now();

    private UUID reviewedByUserId;

    private Instant reviewedAt;

    private String reviewerNote;
}
