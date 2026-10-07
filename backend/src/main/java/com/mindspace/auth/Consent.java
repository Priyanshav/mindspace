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
 * A recorded agreement to one legal document, at one version.
 *
 * <p>The version is the point of this table. "The user agreed to the privacy
 * policy" is not a useful record on its own - when the policy changes we need
 * to know who agreed to which version so we can ask the right people again.
 * That matters more here than on a typical product because the platform
 * processes health data.
 */
@Entity
@Table(name = "consents")
@Getter
@Setter
@NoArgsConstructor
public class Consent {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    /** TERMS_OF_SERVICE | PRIVACY_POLICY | HEALTH_DATA_PROCESSING | CLINICAL_NOTES */
    @Column(nullable = false)
    private String consentType;

    @Column(nullable = false)
    private String documentVersion;

    @Column(nullable = false)
    private Instant grantedAt = Instant.now();

    private Instant revokedAt;

    private String ipAddress;
}
