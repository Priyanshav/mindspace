package com.mindspace.psychiatrists.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A practitioner as patients see them.
 *
 * <p><b>There is no licence number here, in any form.</b> It is stored
 * encrypted and only ever decrypted for an administrator reviewing the
 * application. A verified badge is what a patient needs; the number itself
 * would be a document identifier sitting in a public API response.
 *
 * @param id                the practitioner profile id, used for booking
 * @param userId            their user account
 * @param displayName       their name
 * @param username          their handle, linking to their profile
 * @param avatarMediaId     their photo, may be null
 * @param avatarUrl         signed image URL for their photo, may be null
 * @param bio               how they describe themselves, or null if they have
 *                          not written one yet
 * @param specialties       what they treat
 * @param languages         languages they work in
 * @param yearsExperience   years in practice, may be null
 * @param sessionRateCents  price per session in the smallest currency unit
 * @param currency          ISO currency code
 * @param sessionMinutes    length of one session
 * @param timezone          their timezone, so the UI can say "their local time"
 * @param verified          whether verification is complete
 * @param acceptingNewPatients whether they have space
 * @param licenseIssuingBody who verified them professionally, e.g. "GMC"
 * @param verifiedAt   when the platform checked their registration, so a
 *                     patient can see how recent that check is. null when
 *                     they are not verified - which includes a pending
 *                     application and a rejected one, since rejecting clears
 *                     the date rather than leaving a stale 'verified on'
 */
public record PractitionerResponse(
        UUID id,
        UUID userId,
        String displayName,
        String username,
        UUID avatarMediaId,
        String avatarUrl,
        String bio,
        List<String> specialties,
        List<String> languages,
        Short yearsExperience,
        int sessionRateCents,
        String currency,
        short sessionMinutes,
        String timezone,
        boolean verified,
        boolean acceptingNewPatients,
        String licenseIssuingBody,
        Instant verifiedAt
) {
}
