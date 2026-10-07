package com.mindspace.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A person with an account. Patients, practitioners, moderators and the owner
 * are all rows in this one table; what they may do comes from their roles.
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private String email;

    /** Null until the user clicks the link in their verification email. */
    private Instant emailVerifiedAt;

    /** Null for accounts that only ever sign in with Google. */
    private String passwordHash;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false)
    private String displayName;

    private UUID avatarMediaId;

    private String bio;

    /**
     * An IANA timezone name such as "Asia/Kolkata". This decides what "today"
     * means for the once-per-day mood check-in, so it is never left empty.
     */
    @Column(nullable = false)
    private String timezone = "UTC";

    @Column(nullable = false)
    private String locale = "en";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.ACTIVE;

    /** Reset to zero on any successful sign-in. */
    @Column(nullable = false)
    private int failedLoginCount = 0;

    /** Set when too many failed attempts happen in a row. */
    private Instant lockedUntil;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** Soft delete, so a departed user's comments do not break foreign keys. */
    private Instant deletedAt;

    /** True when the account is currently locked out after failed sign-ins. */
    public boolean isCurrentlyLocked() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }
}
