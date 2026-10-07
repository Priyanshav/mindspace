package com.mindspace.psychiatrists;

import com.mindspace.psychiatrists.dto.ApplicationReviewResponse;
import com.mindspace.psychiatrists.dto.PractitionerApplicationRequest;
import com.mindspace.psychiatrists.dto.UpdatePractitionerProfileRequest;
import com.mindspace.psychiatrists.dto.PractitionerResponse;
import com.mindspace.psychiatrists.dto.RejectApplicationRequest;
import com.mindspace.psychiatrists.dto.SetAcceptingRequest;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Practitioner applications, profiles, and the public directory.
 *
 * <p>The directory is readable without signing in, so somebody deciding whether
 * to join can see who is here first. It contains verified practitioners only,
 * and never a licence number.
 *
 * <p>The review endpoints require {@code psychiatrist:verification:decide},
 * which only administrators hold.
 */
@RestController
@Tag(name = "Practitioners")
public class PsychiatristController {

    private final PsychiatristService psychiatristService;

    public PsychiatristController(PsychiatristService psychiatristService) {
        this.psychiatristService = psychiatristService;
    }

    // -----------------------------------------------------------------------
    // The directory
    // -----------------------------------------------------------------------

    @GetMapping("/api/psychiatrists")
    @Operation(summary = "Verified practitioners",
            description = "Readable without signing in. Never includes applicants.")
    public ResponseEntity<List<PractitionerResponse>> directory(
            @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(psychiatristService.directory(page));
    }

    @GetMapping("/api/psychiatrists/{psychiatristProfileId}")
    @Operation(summary = "One practitioner's public profile")
    public ResponseEntity<PractitionerResponse> one(@PathVariable UUID psychiatristProfileId) {
        return ResponseEntity.ok(psychiatristService.publicProfile(psychiatristProfileId));
    }

    // -----------------------------------------------------------------------
    // Applying and managing my own profile
    // -----------------------------------------------------------------------

    @PostMapping("/api/psychiatrists/apply")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_APPLICATION_SUBMIT + "')")
    @Operation(summary = "Submit a verification application",
            description = "The licence number is encrypted before storage and only ever "
                    + "decrypted for an administrator reviewing the application.")
    public ResponseEntity<PractitionerResponse> apply(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody PractitionerApplicationRequest request) {

        return ResponseEntity.ok(psychiatristService.submitApplication(caller.id(), request));
    }

    @GetMapping("/api/psychiatrists/me")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_APPLICATION_SUBMIT + "')"
            + " or hasAuthority('" + Permissions.PSYCHIATRIST_PROFILE_WRITE_OWN + "')")
    @Operation(summary = "My practitioner profile, whatever its status")
    public ResponseEntity<PractitionerResponse> me(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(psychiatristService.myProfile(caller.id()));
    }

    @PutMapping("/api/psychiatrists/me")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_PROFILE_WRITE_OWN + "')")
    @Operation(summary = "Update my profile",
            description = "Bio, rate, currency, session length, specialties, languages, "
                    + "years of experience and timezone. Every field is optional - omit "
                    + "one to leave it unchanged. Licence details are not accepted here "
                    + "at all: they are the fact the platform verified, so changing them "
                    + "goes through a fresh application rather than a settings form.")
    public ResponseEntity<PractitionerResponse> updateMe(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody UpdatePractitionerProfileRequest request) {

        return ResponseEntity.ok(psychiatristService.updateOwnProfile(caller.id(), request));
    }

    @PostMapping("/api/psychiatrists/me/accepting")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_PROFILE_WRITE_OWN + "')")
    @Operation(summary = "Open or close my books")
    public ResponseEntity<PractitionerResponse> setAccepting(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody SetAcceptingRequest request) {

        return ResponseEntity.ok(psychiatristService.setAcceptingNewPatients(
                caller.id(), request.acceptingNewPatients()));
    }

    // -----------------------------------------------------------------------
    // Reviewing applications
    // -----------------------------------------------------------------------

    @GetMapping("/api/admin/psychiatrist-applications")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_VERIFICATION_DECIDE + "')")
    @Operation(summary = "The review queue", description = "Oldest application first.")
    public ResponseEntity<List<ApplicationReviewResponse>> queue() {
        return ResponseEntity.ok(psychiatristService.pendingApplications());
    }

    @GetMapping("/api/admin/psychiatrist-applications/{psychiatristProfileId}")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_VERIFICATION_DECIDE + "')")
    @Operation(summary = "Open one application",
            description = "Includes the decrypted licence number for checking against the "
                    + "public register. Every read is audited.")
    public ResponseEntity<ApplicationReviewResponse> review(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID psychiatristProfileId) {

        return ResponseEntity.ok(
                psychiatristService.reviewApplication(caller.id(), psychiatristProfileId));
    }

    @PostMapping("/api/admin/psychiatrist-applications/{psychiatristProfileId}/approve")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_VERIFICATION_DECIDE + "')")
    @Operation(summary = "Approve an application",
            description = "Also swaps the account's role to PSYCHIATRIST_VERIFIED, which is "
                    + "what actually lets them take bookings.")
    public ResponseEntity<PractitionerResponse> approve(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID psychiatristProfileId) {

        return ResponseEntity.ok(psychiatristService.approve(caller.id(), psychiatristProfileId));
    }

    @PostMapping("/api/admin/psychiatrist-applications/{psychiatristProfileId}/reject")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_VERIFICATION_DECIDE + "')")
    @Operation(summary = "Reject an application", description = "A reason is required.")
    public ResponseEntity<PractitionerResponse> reject(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID psychiatristProfileId,
            @Valid @RequestBody RejectApplicationRequest request) {

        return ResponseEntity.ok(psychiatristService.reject(
                caller.id(), psychiatristProfileId, request.reason()));
    }
}
