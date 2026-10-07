package com.mindspace.psychiatrists.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * The parts of their own profile a verified practitioner may change.
 *
 * <p>WHY THIS IS NOT {@link PractitionerApplicationRequest}
 *
 * <p>The update endpoint used to accept the application request, which was
 * convenient and wrong. That record marks {@code licenseNumber},
 * {@code licenseIssuingBody} and {@code timezone} as {@code @NotBlank},
 * because an application without them is not an application. But the update
 * path deliberately ignores the licence fields - a practitioner cannot edit
 * the fact the platform verified.
 *
 * <p>So the endpoint demanded a licence number, threw it away, and rejected
 * the request if it was missing. A practitioner fixing a typo in their bio
 * got "Please provide your licence number" about a field the server had no
 * intention of reading. Worse, the honest client behaviour - leave it blank,
 * since the server never sends the encrypted number back - was the one thing
 * guaranteed to fail.
 *
 * <p>The fix is a request type that lists what it actually takes. Nothing is
 * mandatory here: every field is optional and a null means "leave this one
 * alone", which is what a settings form needs.
 *
 * @param specialties      what they treat, or null to leave unchanged
 * @param languages        languages they work in, or null to leave unchanged
 * @param bio              how they describe themselves, or null to leave
 *                         unchanged. An empty string does clear it - somebody
 *                         is allowed to delete their bio
 * @param yearsExperience  years in practice, or null to leave unchanged
 * @param sessionRateCents price per session in the smallest currency unit, or
 *                         null to leave unchanged
 * @param currency         ISO currency code, or null to leave unchanged
 * @param sessionMinutes   length of one session, or null to leave unchanged
 * @param timezone         their IANA timezone, or null to leave unchanged.
 *                         Changing it re-interprets their existing working
 *                         hours, so the client warns about it
 */
public record UpdatePractitionerProfileRequest(

        @Size(max = 20, message = "Please choose up to 20 specialties.")
        List<String> specialties,

        @Size(max = 20, message = "Please list up to 20 languages.")
        List<String> languages,

        @Size(max = 2000, message = "Please keep your bio under 2000 characters.")
        String bio,

        @Min(value = 0, message = "Years of experience can't be negative.")
        @Max(value = 70, message = "Please check the years of experience.")
        Integer yearsExperience,

        @Min(value = 0, message = "A rate can't be negative.")
        Integer sessionRateCents,

        @Size(min = 3, max = 3, message = "Currency should be a 3-letter code, e.g. EUR.")
        String currency,

        @Min(value = 10, message = "Sessions must be at least 10 minutes.")
        @Max(value = 480, message = "Sessions must be 8 hours or less.")
        Integer sessionMinutes,

        @Size(max = 64)
        String timezone
) {
}
