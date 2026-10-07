package com.mindspace.psychiatrists.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An application as the reviewing administrator sees it.
 *
 * <p>This is the <b>only</b> response in the product that contains a decrypted
 * licence number, because checking it against a public register is the entire
 * point of the review. Every read of this is written to the audit log.
 *
 * @param id                 the profile id
 * @param userId             the applicant's account
 * @param displayName        their name
 * @param email              their email, so the reviewer can contact them
 * @param licenseNumber      decrypted, for checking against the register
 * @param licenseIssuingBody which register to check
 * @param specialties        what they say they treat
 * @param languages          languages they work in
 * @param yearsExperience    years in practice, or null if they did not say
 * @param bio                their self-description, or null if they left it
 *                           blank
 * @param verificationStatus PENDING, APPROVED, REJECTED or WITHDRAWN
 * @param documentCount      how many documents they uploaded
 * @param submittedAt        when they applied
 */
public record ApplicationReviewResponse(
        UUID id,
        UUID userId,
        String displayName,
        String email,
        String licenseNumber,
        String licenseIssuingBody,
        List<String> specialties,
        List<String> languages,
        Short yearsExperience,
        String bio,
        String verificationStatus,
        long documentCount,
        Instant submittedAt
) {
}
