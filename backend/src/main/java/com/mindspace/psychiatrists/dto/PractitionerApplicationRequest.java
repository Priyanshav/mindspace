package com.mindspace.psychiatrists.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A practitioner applying to be verified.
 *
 * @param licenseNumber      their registration number; encrypted before storage
 * @param licenseIssuingBody who issued it, e.g. "GMC" or "Ärztekammer Berlin"
 * @param specialties        what they treat
 * @param languages          languages they can work in
 * @param bio                how they describe themselves to patients
 * @param yearsExperience    years in practice
 * @param sessionRateCents   price per session in the smallest currency unit
 * @param currency           ISO currency code
 * @param sessionMinutes     length of one session
 * @param timezone           their IANA timezone; availability is written in it
 */
public record PractitionerApplicationRequest(

        @NotBlank(message = "Please provide your licence number.")
        @Size(max = 100)
        String licenseNumber,

        @NotBlank(message = "Please say who issued your licence.")
        @Size(max = 120)
        String licenseIssuingBody,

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

        @NotBlank(message = "Please choose your timezone.")
        @Size(max = 64)
        String timezone
) {
}
