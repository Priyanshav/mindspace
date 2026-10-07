package com.mindspace.moderation;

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
 * A user telling us something is wrong.
 *
 * <p>The unique constraint on (reporter, target type, target id) means one
 * person can report the same thing once. That prevents a single user inflating
 * a report count to force action, while still letting many different people
 * report the same post - which is genuine signal.
 */
@Entity
@Table(name = "reports")
@Getter
@Setter
@NoArgsConstructor
public class Report {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID reporterUserId;

    @Column(nullable = false, length = 20)
    private String targetType;

    @Column(nullable = false, updatable = false)
    private UUID targetId;

    /** Chosen from a fixed list in the UI, e.g. HARASSMENT or SELF_HARM. */
    @Column(nullable = false, length = 40)
    private String reasonCode;

    @Column(length = 1000)
    private String details;

    /** OPEN, ACTIONED or DISMISSED. */
    @Column(nullable = false, length = 15)
    private String status = "OPEN";

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
