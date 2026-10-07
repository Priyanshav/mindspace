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
 * A decision a moderator made, and why.
 *
 * <p>{@code reason} is {@code NOT NULL} in the schema, so every action has a
 * written justification. That is not paperwork: a moderation decision that
 * nobody can explain afterwards cannot be appealed, cannot be reviewed for
 * consistency, and cannot be defended if it is challenged.
 *
 * <p>Actions are never deleted or edited. Reversing one means recording a
 * RESTORE, so the sequence of decisions stays readable.
 */
@Entity
@Table(name = "moderation_actions")
@Getter
@Setter
@NoArgsConstructor
public class ModerationAction {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID moderatorUserId;

    /** The report this action answers, if it came from one. */
    private UUID reportId;

    @Column(nullable = false, length = 20)
    private String targetType;

    @Column(nullable = false, updatable = false)
    private UUID targetId;

    /** REMOVE, RESTORE, WARN, SUSPEND or DISMISS. */
    @Column(nullable = false, length = 20)
    private String action;

    @Column(nullable = false)
    private String reason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
