package com.mindspace.auth;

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
 * One issued refresh token.
 *
 * <p>Two details drive the whole design:
 *
 * <p><b>1. We store a hash, never the token.</b> If this table leaked, the rows
 * would not let anyone sign in as anybody.
 *
 * <p><b>2. {@code replacedByTokenId} builds a chain.</b> Normal rotation: a
 * token is used once, immediately revoked, and points at its replacement. If a
 * revoked token is ever presented again, that means someone kept a copy - so
 * we revoke the entire chain for that user and force a fresh sign-in. Detecting
 * that reuse is the only reason rotation is worth doing; rotating without it
 * just changes strings around.
 */
@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
public class RefreshToken {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant revokedAt;

    private UUID replacedByTokenId;

    /** Shown on the "connected devices" screen so a user can recognise it. */
    private String userAgent;

    private String ipAddress;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired() {
        return expiresAt.isBefore(Instant.now());
    }

    /** A token is only usable if it is neither revoked nor past its expiry. */
    public boolean isUsable() {
        return !isRevoked() && !isExpired();
    }
}
