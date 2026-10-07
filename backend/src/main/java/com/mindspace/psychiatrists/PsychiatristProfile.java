package com.mindspace.psychiatrists;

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
 * A practitioner's professional profile.
 *
 * <p>Two things about this class are worth knowing before changing it.
 *
 * <p><b>The licence number is stored encrypted.</b> The column holds
 * ciphertext, and the field is named {@code licenseNumberEncrypted} so that
 * nobody logs it or puts it in an API response by accident. Decryption goes
 * through {@link com.mindspace.common.crypto.FieldEncryptionService} and only
 * happens when an admin is reviewing the application.
 *
 * <p><b>{@code verificationStatus} gates everything.</b> Only APPROVED
 * practitioners appear in the directory, take bookings, or can write clinical
 * notes. Anything else is treated as an applicant.
 */
@Entity
@Table(name = "psychiatrist_profiles")
@Getter
@Setter
@NoArgsConstructor
public class PsychiatristProfile {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    /** Ciphertext. Never return this from an endpoint. */
    @Column(nullable = false)
    private String licenseNumberEncrypted;

    @Column(nullable = false, length = 120)
    private String licenseIssuingBody;

    /**
     * Postgres text[] columns.
     *
     * <p>Arrays rather than a join table because these are short, unordered
     * lists that are only ever read and written whole. A join table would mean
     * two extra queries to render a profile card and buys nothing.
     */
    @Column(nullable = false)
    private String[] specialties = new String[0];

    @Column(nullable = false)
    private String[] languages = new String[0];

    @Column(length = 2000)
    private String bio;

    private Short yearsExperience;

    /**
     * Money in the smallest currency unit, as an integer.
     *
     * <p>Never a floating point number. 0.1 + 0.2 is not 0.3 in binary
     * floating point, and that error compounding across an invoice is how
     * billing totals end up a cent out and impossible to reconcile.
     */
    @Column(nullable = false)
    private int sessionRateCents = 0;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Column(nullable = false)
    private short sessionMinutes = 50;

    /** The practitioner's own timezone. Availability rules are written in it. */
    @Column(nullable = false, length = 64)
    private String timezone = "UTC";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    private Instant verifiedAt;

    private UUID verifiedByUserId;

    private String rejectionReason;

    /** A verified practitioner can close their books without leaving. */
    @Column(nullable = false)
    private boolean acceptingNewPatients = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** True only for a fully checked practitioner who may see patients. */
    public boolean isApproved() {
        return verificationStatus == VerificationStatus.APPROVED;
    }
}
