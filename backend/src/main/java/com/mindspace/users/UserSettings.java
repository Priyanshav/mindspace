package com.mindspace.users;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * Per-user preferences.
 *
 * <p>Split out from the User table because these are read rarely (once when
 * the app loads) while User is read on almost every request. It also means
 * adding a new preference does not touch the table the sign-in path depends on.
 */
@Entity
@Table(name = "user_settings")
@Getter
@Setter
@NoArgsConstructor
public class UserSettings {

    /** The user id IS the primary key: exactly one settings row per person. */
    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ThemePreference theme = ThemePreference.LIGHT;

    /**
     * An explicit override for reduced motion. Null means "follow whatever the
     * operating system reports", which is the default and the right behaviour
     * for most people.
     */
    private Boolean reducedMotion;

    /**
     * Stored as jsonb. These are lists of on/off switches we expect to grow,
     * and a new notification type should not require a database migration.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String notificationPrefs = "{}";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String privacyPrefs = "{}";

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public UserSettings(UUID userId) {
        this.userId = userId;
    }
}
