package com.mindspace.mood.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One practitioner a patient shares their mood history with.
 *
 * @param psychiatristProfileId  the practitioner's profile id
 * @param psychiatristName       their display name, so the settings screen can
 *                               say "Dr Okafor" rather than show a uuid
 * @param grantedAt              when sharing started
 */
public record MoodShareResponse(
        UUID psychiatristProfileId,
        String psychiatristName,
        Instant grantedAt
) {
}
