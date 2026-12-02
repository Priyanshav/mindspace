package com.mindspace.psychiatrists;

import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.crypto.FieldEncryptionService;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.media.MediaService;
import com.mindspace.psychiatrists.dto.ApplicationReviewResponse;
import com.mindspace.psychiatrists.dto.PractitionerApplicationRequest;
import com.mindspace.psychiatrists.dto.UpdatePractitionerProfileRequest;
import com.mindspace.psychiatrists.dto.PractitionerResponse;
import com.mindspace.security.RoleCodes;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Practitioner applications, verification, and the public directory.
 *
 * <h2>The verification flow, and why it is shaped like this</h2>
 *
 * <p>Somebody signs up with {@code applyAsPsychiatrist}, which gives them the
 * PSYCHIATRIST_PENDING role. That role can submit an application and almost
 * nothing else - it cannot post, cannot be booked, and cannot write notes.
 *
 * <p>An administrator with {@code psychiatrist:verification:decide} reviews the
 * application, sees the decrypted licence number, checks it against the public
 * register, and either approves or rejects. Approving swaps their role to
 * PSYCHIATRIST_VERIFIED, which is the only role that can take bookings.
 *
 * <p><b>Nothing about this is automatic.</b> There is no self-verification, no
 * "verified after 30 days", and no way to skip the review. On a platform where
 * a verified badge tells a vulnerable person "this is a real doctor", that
 * badge has to mean a human checked.
 */
@Service
public class PsychiatristService {

    private static final int DIRECTORY_PAGE_SIZE = 20;

    private final PsychiatristProfileRepository psychiatristProfileRepository;
    private final UserRepository userRepository;
    private final FieldEncryptionService fieldEncryptionService;
    private final AuditLogWriter auditLogWriter;
    private final PractitionerRoleUpdater practitionerRoleUpdater;
    private final MediaService mediaService;

    public PsychiatristService(PsychiatristProfileRepository psychiatristProfileRepository,
                               UserRepository userRepository,
                               FieldEncryptionService fieldEncryptionService,
                               AuditLogWriter auditLogWriter,
                               PractitionerRoleUpdater practitionerRoleUpdater,
                               MediaService mediaService) {
        this.psychiatristProfileRepository = psychiatristProfileRepository;
        this.userRepository = userRepository;
        this.fieldEncryptionService = fieldEncryptionService;
        this.auditLogWriter = auditLogWriter;
        this.practitionerRoleUpdater = practitionerRoleUpdater;
        this.mediaService = mediaService;
    }

    // -----------------------------------------------------------------------
    // Applying
    // -----------------------------------------------------------------------

    /**
     * Submits or updates an application.
     *
     * <p>Resubmitting while PENDING updates the same application rather than
     * creating a second, because a unique constraint allows one profile per
     * user - and because an applicant correcting a typo should not go to the
     * back of the queue.
     *
     * <p>An APPROVED practitioner cannot use this to change their licence
     * details. That would let somebody get verified on one licence and then
     * quietly swap it, which defeats the check entirely. They have to be
     * re-reviewed.
     */
    @Transactional
    public PractitionerResponse submitApplication(UUID applicantUserId,
                                                  PractitionerApplicationRequest request) {

        Optional<PsychiatristProfile> existing =
                psychiatristProfileRepository.findByUserId(applicantUserId);

        if (existing.isPresent()
                && existing.get().getVerificationStatus() == VerificationStatus.APPROVED) {
            throw new ConflictException("ALREADY_VERIFIED",
                    "You're already verified. Contact support to change your licence details.");
        }

        PsychiatristProfile profile = existing.orElseGet(PsychiatristProfile::new);
        profile.setUserId(applicantUserId);
        profile.setLicenseNumberEncrypted(
                fieldEncryptionService.encrypt(request.licenseNumber().trim()));
        profile.setLicenseIssuingBody(request.licenseIssuingBody().trim());
        profile.setSpecialties(toArray(request.specialties()));
        profile.setLanguages(toArray(request.languages()));
        profile.setBio(request.bio());
        profile.setYearsExperience(request.yearsExperience() == null
                ? null : request.yearsExperience().shortValue());
        profile.setSessionRateCents(request.sessionRateCents() == null
                ? 0 : request.sessionRateCents());
        profile.setCurrency(request.currency() == null
                ? "USD" : request.currency().toUpperCase());
        profile.setSessionMinutes(request.sessionMinutes() == null
                ? (short) 50 : request.sessionMinutes().shortValue());
        profile.setTimezone(request.timezone());

        // A resubmission after a rejection goes back to PENDING, and the old
        // rejection reason is cleared so a reviewer is not reading a stale one.
        profile.setVerificationStatus(VerificationStatus.PENDING);
        profile.setRejectionReason(null);
        profile.setUpdatedAt(Instant.now());

        psychiatristProfileRepository.save(profile);

        auditLogWriter.record(applicantUserId, AuditActions.PSYCHIATRIST_APPLICATION_SUBMITTED,
                "PSYCHIATRIST_PROFILE", profile.getId());

        return toPractitionerResponse(profile);
    }

    /** The practitioner's own profile, whatever its status. */
    @Transactional(readOnly = true)
    public PractitionerResponse myProfile(UUID practitionerUserId) {
        PsychiatristProfile profile = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new NotFoundException("You haven't applied yet."));
        return toPractitionerResponse(profile);
    }

    /**
     * Updates the parts of a profile a verified practitioner may change.
     *
     * <p>Bio, rate, session length, specialties, languages and whether they are
     * accepting patients. Deliberately not the licence number or the
     * verification status - see {@link #submitApplication}.
     */
    @Transactional
    public PractitionerResponse updateOwnProfile(UUID practitionerUserId,
                                                 UpdatePractitionerProfileRequest request) {

        PsychiatristProfile profile = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new NotFoundException("You haven't applied yet."));

        // Every field is "null means leave it alone", so a client can send a
        // partial update without having to echo back values it never showed
        // the user. The one exception is bio: an empty string clears it,
        // because somebody is allowed to delete what they wrote about
        // themselves, and null-versus-empty is the only way to tell "I did not
        // touch this" from "I deleted it".
        if (request.bio() != null) {
            profile.setBio(request.bio());
        }
        if (request.specialties() != null) {
            profile.setSpecialties(toArray(request.specialties()));
        }
        if (request.languages() != null) {
            profile.setLanguages(toArray(request.languages()));
        }
        if (request.yearsExperience() != null) {
            profile.setYearsExperience(request.yearsExperience().shortValue());
        }
        if (request.sessionRateCents() != null) {
            profile.setSessionRateCents(request.sessionRateCents());
        }
        if (request.currency() != null && !request.currency().isBlank()) {
            profile.setCurrency(request.currency().toUpperCase());
        }
        if (request.sessionMinutes() != null) {
            profile.setSessionMinutes(request.sessionMinutes().shortValue());
        }
        if (request.timezone() != null && !request.timezone().isBlank()) {
            profile.setTimezone(request.timezone());
        }

        profile.setUpdatedAt(Instant.now());
        psychiatristProfileRepository.save(profile);

        return toPractitionerResponse(profile);
    }

    /** Opens or closes the practitioner's books. */
    @Transactional
    public PractitionerResponse setAcceptingNewPatients(UUID practitionerUserId, boolean accepting) {
        PsychiatristProfile profile = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new NotFoundException("You haven't applied yet."));
        profile.setAcceptingNewPatients(accepting);
        profile.setUpdatedAt(Instant.now());
        psychiatristProfileRepository.save(profile);
        return toPractitionerResponse(profile);
    }

    // -----------------------------------------------------------------------
    // The public directory
    // -----------------------------------------------------------------------

    /**
     * Verified practitioners, for patients to browse.
     *
     * <p>The query filters on APPROVED, so an applicant can never appear here
     * however they are sorted or paged.
     */
    @Transactional(readOnly = true)
    public List<PractitionerResponse> directory(int pageNumber) {

        Page<PsychiatristProfile> page = psychiatristProfileRepository.findByVerificationStatus(
                VerificationStatus.APPROVED,
                PageRequest.of(Math.max(pageNumber, 0), DIRECTORY_PAGE_SIZE,
                        Sort.by(Sort.Direction.DESC, "acceptingNewPatients")
                                .and(Sort.by(Sort.Direction.ASC, "createdAt"))));

        List<PractitionerResponse> responses = new ArrayList<>();
        for (PsychiatristProfile profile : page.getContent()) {
            responses.add(toPractitionerResponse(profile));
        }
        return responses;
    }

    /** One verified practitioner's public profile. */
    @Transactional(readOnly = true)
    public PractitionerResponse publicProfile(UUID psychiatristProfileId) {

        PsychiatristProfile profile = psychiatristProfileRepository.findById(psychiatristProfileId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that practitioner."));

        if (!profile.isApproved()) {
            // Same message as a missing profile, so the directory cannot be
            // used to discover who has applied.
            throw new NotFoundException("We couldn't find that practitioner.");
        }
        return toPractitionerResponse(profile);
    }

    // -----------------------------------------------------------------------
    // Reviewing applications
    // -----------------------------------------------------------------------

    /** The review queue, oldest application first. */
    @Transactional(readOnly = true)
    public List<ApplicationReviewResponse> pendingApplications() {

        List<ApplicationReviewResponse> queue = new ArrayList<>();
        for (PsychiatristProfile profile : psychiatristProfileRepository
                .findByVerificationStatusOrderByCreatedAtAsc(VerificationStatus.PENDING)) {
            queue.add(toReviewResponse(profile));
        }
        return queue;
    }

    /**
     * Reads one application in full, including the decrypted licence number.
     *
     * <p>Audited every time. This is the most privileged read in the
     * administrative interface, and an unaudited one would leave no way to
     * answer "who looked up this doctor's licence?".
     */
    @Transactional
    public ApplicationReviewResponse reviewApplication(UUID reviewerUserId,
                                                       UUID psychiatristProfileId) {

        PsychiatristProfile profile = psychiatristProfileRepository.findById(psychiatristProfileId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that application."));

        auditLogWriter.record(reviewerUserId, AuditActions.PSYCHIATRIST_APPLICATION_VIEWED,
                "PSYCHIATRIST_PROFILE", profile.getId(),
                "Administrator opened an application, including the licence number",
                Map.of(), null);

        return toReviewResponse(profile);
    }

    /**
     * Approves an application and promotes the account.
     *
     * <p>The role change is the important half. Without it the profile would
     * say APPROVED while the account still held PSYCHIATRIST_PENDING, and every
     * permission check would still refuse them - a verified practitioner who
     * cannot do anything, with nothing obviously wrong.
     */
    @Transactional
    public PractitionerResponse approve(UUID reviewerUserId, UUID psychiatristProfileId) {

        PsychiatristProfile profile = psychiatristProfileRepository.findById(psychiatristProfileId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that application."));

        if (profile.getVerificationStatus() == VerificationStatus.APPROVED) {
            throw new ConflictException("ALREADY_APPROVED",
                    "This practitioner is already verified.");
        }

        profile.setVerificationStatus(VerificationStatus.APPROVED);
        profile.setVerifiedAt(Instant.now());
        profile.setVerifiedByUserId(reviewerUserId);
        profile.setRejectionReason(null);
        profile.setUpdatedAt(Instant.now());
        psychiatristProfileRepository.save(profile);

        practitionerRoleUpdater.promoteToVerified(profile.getUserId(), reviewerUserId);

        auditLogWriter.record(reviewerUserId, AuditActions.PSYCHIATRIST_APPROVED,
                "PSYCHIATRIST_PROFILE", profile.getId(), null,
                Map.of("practitionerUserId", profile.getUserId().toString()), null);

        return toPractitionerResponse(profile);
    }

    /**
     * Rejects an application.
     *
     * <p>A reason is required, and the database enforces it too. A rejection
     * nobody can explain is one the applicant cannot fix and cannot appeal.
     */
    @Transactional
    public PractitionerResponse reject(UUID reviewerUserId,
                                       UUID psychiatristProfileId,
                                       String reason) {

        if (reason == null || reason.isBlank()) {
            throw new ConflictException("REASON_REQUIRED",
                    "Please give a reason so the applicant knows what to do next.");
        }

        PsychiatristProfile profile = psychiatristProfileRepository.findById(psychiatristProfileId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that application."));

        profile.setVerificationStatus(VerificationStatus.REJECTED);
        profile.setRejectionReason(reason.trim());
        profile.setVerifiedAt(null);
        profile.setVerifiedByUserId(reviewerUserId);
        profile.setUpdatedAt(Instant.now());
        psychiatristProfileRepository.save(profile);

        auditLogWriter.record(reviewerUserId, AuditActions.PSYCHIATRIST_REJECTED,
                "PSYCHIATRIST_PROFILE", profile.getId(), reason, Map.of(), null);

        return toPractitionerResponse(profile);
    }

    // -----------------------------------------------------------------------
    // Turning rows into responses
    // -----------------------------------------------------------------------

    private PractitionerResponse toPractitionerResponse(PsychiatristProfile profile) {

        User user = userRepository.findById(profile.getUserId())
                .orElseThrow(() -> new NotFoundException("Practitioner account not found."));

        return new PractitionerResponse(
                profile.getId(),
                profile.getUserId(),
                user.getDisplayName(),
                user.getUsername(),
                user.getAvatarMediaId(),
                mediaService.avatarUrlOrNull(user.getAvatarMediaId()),
                profile.getBio(),
                Arrays.asList(profile.getSpecialties()),
                Arrays.asList(profile.getLanguages()),
                profile.getYearsExperience(),
                profile.getSessionRateCents(),
                profile.getCurrency(),
                profile.getSessionMinutes(),
                profile.getTimezone(),
                profile.isApproved(),
                profile.isAcceptingNewPatients(),
                profile.getLicenseIssuingBody(),
                profile.getVerifiedAt());
    }

    private ApplicationReviewResponse toReviewResponse(PsychiatristProfile profile) {

        User user = userRepository.findById(profile.getUserId())
                .orElseThrow(() -> new NotFoundException("Applicant account not found."));

        return new ApplicationReviewResponse(
                profile.getId(),
                profile.getUserId(),
                user.getDisplayName(),
                user.getEmail(),
                fieldEncryptionService.decrypt(profile.getLicenseNumberEncrypted()),
                profile.getLicenseIssuingBody(),
                Arrays.asList(profile.getSpecialties()),
                Arrays.asList(profile.getLanguages()),
                profile.getYearsExperience(),
                profile.getBio(),
                profile.getVerificationStatus().name(),
                0,
                profile.getCreatedAt());
    }

    /** Postgres text[] columns want an array; the API speaks lists. */
    private String[] toArray(List<String> values) {
        if (values == null) {
            return new String[0];
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .toArray(String[]::new);
    }
}
