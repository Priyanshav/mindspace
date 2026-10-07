package com.mindspace.mood;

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
 * A patient's permission for one practitioner to read their mood history.
 *
 * <p>No row means not shared. Revoking sets {@code revokedAt} rather than
 * deleting the row, so the question "was this ever shared, and when did that
 * stop?" stays answerable - which matters if a patient later asks what a
 * practitioner was able to see.
 */
@Entity
@Table(name = "mood_share_grants")
@Getter
@Setter
@NoArgsConstructor
public class MoodShareGrant {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID patientUserId;

    @Column(nullable = false, updatable = false)
    private UUID psychiatristProfileId;

    @Column(nullable = false, updatable = false)
    private Instant grantedAt = Instant.now();

    /** Null while the share is active. */
    private Instant revokedAt;

    public boolean isActive() {
        return revokedAt == null;
    }
}
