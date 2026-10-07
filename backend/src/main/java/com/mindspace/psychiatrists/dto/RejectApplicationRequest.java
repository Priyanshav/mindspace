package com.mindspace.psychiatrists.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Why a practitioner application is being rejected.
 *
 * <p>Required here, in contrast to declining a single booking. This decision
 * stops someone practising on the platform, and it is appealable: an applicant
 * who is told "rejected" and nothing else cannot fix a wrong licence number or
 * re-upload an unreadable document.
 *
 * <p>The service layer already refused a blank reason, so this is not a new
 * rule. What is new is WHERE it is enforced. Previously the endpoint took an
 * untyped map, so the check happened deep in the service and surfaced as a 409
 * CONFLICT - which is the wrong answer to "you left a required field empty".
 * Validating here produces a 400 with the field named, and the API
 * documentation now shows the field as required instead of describing it in
 * prose that nothing enforces.
 *
 * @param reason what the applicant is told. Required, non-blank.
 */
public record RejectApplicationRequest(
        @NotBlank(message = "Please give a reason so the applicant knows what to do next.")
        @Size(max = 2000, message = "Please keep the reason under 2000 characters.")
        String reason) {
}
