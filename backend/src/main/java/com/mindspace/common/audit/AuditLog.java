package com.mindspace.common.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One privileged action, recorded.
 *
 * <p>Append-only by convention: nothing in the application ever updates or
 * deletes a row here. There is also no foreign key on {@code targetId},
 * deliberately, so that the record survives the thing it describes being
 * deleted. Losing the audit trail when someone removes the evidence would
 * defeat the point of having one.
 */
@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue
    private UUID id;

    /** Null only for actions taken by a scheduled job rather than a person. */
    private UUID actorUserId;

    @Column(nullable = false)
    private String action;

    @Column(nullable = false)
    private String targetType;

    private UUID targetId;

    /** Required by the service layer for destructive admin actions. */
    private String reason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String metadata = "{}";

    private String ipAddress;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
