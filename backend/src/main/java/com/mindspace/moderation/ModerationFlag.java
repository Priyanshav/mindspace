package com.mindspace.moderation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Something the system noticed by itself, or a user reported.
 *
 * <p>A flag is not a decision. It is a note saying "a human should look at
 * this". Only a {@link ModerationAction} changes what people can see.
 * Separating the two means an over-eager keyword list can never silence anyone
 * on its own.
 */
@Entity
@Table(name = "moderation_flags")
@Getter
@Setter
@NoArgsConstructor
public class ModerationFlag {

    @Id
    @GeneratedValue
    private UUID id;

    /** POST, COMMENT, CONTENT_ITEM or USER. */
    @Column(nullable = false, length = 20)
    private String targetType;

    @Column(nullable = false, updatable = false)
    private UUID targetId;

    /** AUTO_KEYWORD, AUTO_NSFW or HUMAN_REPORT. */
    @Column(nullable = false, length = 20)
    private String source;

    /** What kind of problem, e.g. SELF_HARM or HARASSMENT. */
    @Column(nullable = false, length = 40)
    private String flagType;

    /**
     * Confidence from 0 to 1, for automated flags only.
     *
     * <p>A {@link BigDecimal} because the column is {@code numeric(4,3)} and
     * mapping a fixed-precision decimal to a double invites rounding surprises
     * when it is written back.
     */
    private BigDecimal score;

    /** Set when a moderator has dealt with it. */
    private Instant resolvedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
