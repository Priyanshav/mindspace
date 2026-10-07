package com.mindspace.appointments;

import com.mindspace.appointments.dto.AppointmentResponse;
import com.mindspace.appointments.dto.NoteAccessLogEntry;
import com.mindspace.appointments.dto.BookAppointmentRequest;
import com.mindspace.appointments.dto.ClinicalNoteRequest;
import com.mindspace.appointments.dto.ClinicalNoteResponse;
import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.crypto.FieldEncryptionService;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.common.video.VideoCallProvider;
import com.mindspace.psychiatrists.PsychiatristProfile;
import com.mindspace.psychiatrists.PsychiatristProfileRepository;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Booking, confirming, cancelling, and writing up sessions.
 *
 * <h2>The rules that matter here</h2>
 *
 * <p><b>Double booking is stopped by the database.</b> This class checks first
 * so the patient gets a friendly message, but the guarantee comes from the
 * exclusion constraint in migration V11. Two patients tapping the same slot in
 * the same second both pass the Java check; only one passes the constraint, and
 * the other is turned into SLOT_TAKEN by the global exception handler.
 *
 * <p><b>Clinical notes belong to the practitioner who wrote them.</b> Nobody
 * else can read one unless the practitioner shared it with that patient. There
 * is no administrator override, by decision, and adding one would need a
 * migration, a permission and a deliberate change here - which is the point.
 *
 * <p><b>The video link only appears when it is needed.</b> A Jitsi room is
 * protected only by its name being unguessable, so the link is withheld until
 * shortly before the session and hidden again afterwards.
 */
@Service
public class AppointmentService {

    /**
     * How early the join button lights up.
     *
     * <p>Ten minutes: long enough that neither side is waiting on a dead link,
     * short enough that the room is not sitting open all day.
     */
    private static final Duration JOIN_WINDOW_BEFORE = Duration.ofMinutes(10);

    /** How long after the end time the link keeps working, for overruns. */
    private static final Duration JOIN_WINDOW_AFTER = Duration.ofMinutes(30);

    /**
     * The shortest notice a patient can give.
     *
     * <p>Stops a booking for four minutes from now, which nobody can prepare
     * for and which usually means a mis-set clock.
     */
    private static final Duration MINIMUM_NOTICE = Duration.ofMinutes(30);

    private final AppointmentRepository appointmentRepository;
    private final AppointmentNoteRepository appointmentNoteRepository;
    private final AppointmentNoteAccessLogRepository noteAccessLogRepository;
    private final PsychiatristProfileRepository psychiatristProfileRepository;
    private final UserRepository userRepository;
    private final FieldEncryptionService fieldEncryptionService;
    private final VideoCallProvider videoCallProvider;
    private final AuditLogWriter auditLogWriter;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              AppointmentNoteRepository appointmentNoteRepository,
                              AppointmentNoteAccessLogRepository noteAccessLogRepository,
                              PsychiatristProfileRepository psychiatristProfileRepository,
                              UserRepository userRepository,
                              FieldEncryptionService fieldEncryptionService,
                              VideoCallProvider videoCallProvider,
                              AuditLogWriter auditLogWriter) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentNoteRepository = appointmentNoteRepository;
        this.noteAccessLogRepository = noteAccessLogRepository;
        this.psychiatristProfileRepository = psychiatristProfileRepository;
        this.userRepository = userRepository;
        this.fieldEncryptionService = fieldEncryptionService;
        this.videoCallProvider = videoCallProvider;
        this.auditLogWriter = auditLogWriter;
    }

    // -----------------------------------------------------------------------
    // Booking
    // -----------------------------------------------------------------------

    /** Books a slot, as a patient. */
    @Transactional
    public AppointmentResponse book(UUID patientUserId, BookAppointmentRequest request) {

        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findById(request.psychiatristProfileId())
                .orElseThrow(() -> new NotFoundException("We couldn't find that practitioner."));

        if (!practitioner.isApproved()) {
            throw new ForbiddenException(
                    "That practitioner isn't taking bookings yet.");
        }
        if (!practitioner.isAcceptingNewPatients()) {
            throw new ConflictException("NOT_ACCEPTING_PATIENTS",
                    "This practitioner isn't accepting new patients right now.");
        }

        // A practitioner booking themselves is always a mistake, and it would
        // put one person on both sides of a session.
        if (practitioner.getUserId().equals(patientUserId)) {
            throw new ConflictException("CANNOT_BOOK_SELF",
                    "You can't book a session with yourself.");
        }

        Instant startsAt = request.startsAt();
        if (startsAt.isBefore(Instant.now().plus(MINIMUM_NOTICE))) {
            throw new ConflictException("TOO_SOON",
                    "Please choose a time at least 30 minutes from now.");
        }

        // The length comes from the practitioner's profile, never from the
        // request, so a client cannot ask for a longer session than is offered.
        Instant endsAt = startsAt.plus(Duration.ofMinutes(practitioner.getSessionMinutes()));

        // Checked here for a readable error. The database is what guarantees
        // it - see the class comment.
        List<Appointment> clashes = appointmentRepository.findOccupyingSlots(
                practitioner.getId(), AppointmentStatus.OCCUPYING_A_SLOT, startsAt, endsAt);
        if (!clashes.isEmpty()) {
            throw new ConflictException("SLOT_TAKEN",
                    "That time has just been taken. Please pick another slot.");
        }

        Appointment appointment = new Appointment();
        appointment.setPsychiatristProfileId(practitioner.getId());
        appointment.setPatientUserId(patientUserId);
        appointment.setStartsAt(startsAt);
        appointment.setEndsAt(endsAt);
        appointment.setStatus(AppointmentStatus.REQUESTED);
        // Price copied now, so a later rate change cannot rewrite this booking.
        appointment.setPriceCents(practitioner.getSessionRateCents());
        appointment.setCurrency(practitioner.getCurrency());
        appointment.setPatientNote(blankToNull(request.patientNote()));
        appointmentRepository.save(appointment);

        auditLogWriter.record(patientUserId, AuditActions.APPOINTMENT_BOOKED,
                "APPOINTMENT", appointment.getId(), null,
                Map.of("startsAt", startsAt.toString()), null);

        return toResponse(appointment, patientUserId);
    }

    /**
     * The practitioner accepts a booking.
     *
     * <p>The video room is created here rather than at booking time, so a
     * declined request never has a room, and a room only exists for a session
     * that is really happening.
     */
    @Transactional
    public AppointmentResponse confirm(UUID practitionerUserId, UUID appointmentId) {

        Appointment appointment = loadForPractitioner(practitionerUserId, appointmentId);

        if (appointment.getStatus() != AppointmentStatus.REQUESTED) {
            throw new ConflictException("NOT_PENDING",
                    "This booking isn't waiting for a decision.");
        }

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setVideoRoomName(videoCallProvider.createRoomFor(appointment.getId()));
        appointment.setUpdatedAt(Instant.now());
        appointmentRepository.save(appointment);

        auditLogWriter.record(practitionerUserId, AuditActions.APPOINTMENT_CONFIRMED,
                "APPOINTMENT", appointment.getId());

        return toResponse(appointment, practitionerUserId);
    }

    /** The practitioner declines a booking, freeing the slot. */
    @Transactional
    public AppointmentResponse reject(UUID practitionerUserId, UUID appointmentId, String reason) {

        Appointment appointment = loadForPractitioner(practitionerUserId, appointmentId);

        if (appointment.getStatus() != AppointmentStatus.REQUESTED) {
            throw new ConflictException("NOT_PENDING",
                    "This booking isn't waiting for a decision.");
        }

        appointment.setStatus(AppointmentStatus.REJECTED);
        appointment.setCancelledByUserId(practitionerUserId);
        appointment.setCancellationReason(blankToNull(reason));
        appointment.setUpdatedAt(Instant.now());
        appointmentRepository.save(appointment);

        auditLogWriter.record(practitionerUserId, AuditActions.APPOINTMENT_REJECTED,
                "APPOINTMENT", appointment.getId(), reason, Map.of(), null);

        return toResponse(appointment, practitionerUserId);
    }

    /**
     * Either side calls off a confirmed session.
     *
     * <p>Both are allowed, and the row records who did it. A patient who has to
     * cancel should not need to ask permission, and a practitioner who is ill
     * should not have to wait for the patient to cancel for them.
     */
    @Transactional
    public AppointmentResponse cancel(UUID callerUserId, UUID appointmentId, String reason) {

        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that booking."));

        boolean isPatient = appointment.getPatientUserId().equals(callerUserId);
        boolean isPractitioner = isPractitionerFor(appointment, callerUserId);

        if (!isPatient && !isPractitioner) {
            throw new ForbiddenException("This isn't your booking.");
        }
        if (!appointment.isActive()) {
            throw new ConflictException("ALREADY_CLOSED",
                    "This booking has already been closed.");
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setCancelledByUserId(callerUserId);
        appointment.setCancellationReason(blankToNull(reason));
        appointment.setUpdatedAt(Instant.now());
        appointmentRepository.save(appointment);

        auditLogWriter.record(callerUserId, AuditActions.APPOINTMENT_CANCELLED,
                "APPOINTMENT", appointment.getId(), reason,
                Map.of("cancelledBy", isPatient ? "PATIENT" : "PRACTITIONER"), null);

        return toResponse(appointment, callerUserId);
    }

    /** The practitioner marks a finished session, so it leaves the diary. */
    @Transactional
    public AppointmentResponse markOutcome(UUID practitionerUserId,
                                           UUID appointmentId,
                                           boolean patientAttended) {

        Appointment appointment = loadForPractitioner(practitionerUserId, appointmentId);

        if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new ConflictException("NOT_CONFIRMED",
                    "Only a confirmed session can be marked as finished.");
        }

        appointment.setStatus(patientAttended
                ? AppointmentStatus.COMPLETED
                : AppointmentStatus.NO_SHOW);
        appointment.setUpdatedAt(Instant.now());
        appointmentRepository.save(appointment);

        return toResponse(appointment, practitionerUserId);
    }

    // -----------------------------------------------------------------------
    // Reading bookings
    // -----------------------------------------------------------------------

    /** The patient's own bookings. */
    @Transactional(readOnly = true)
    public List<AppointmentResponse> forPatient(UUID patientUserId) {
        List<AppointmentResponse> responses = new ArrayList<>();
        for (Appointment appointment
                : appointmentRepository.findByPatientUserIdOrderByStartsAtDesc(patientUserId)) {
            responses.add(toResponse(appointment, patientUserId));
        }
        return responses;
    }

    /** The practitioner's diary. */
    @Transactional(readOnly = true)
    public List<AppointmentResponse> forPractitioner(UUID practitionerUserId) {

        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new ForbiddenException("You don't have a practitioner profile."));

        List<AppointmentResponse> responses = new ArrayList<>();
        for (Appointment appointment : appointmentRepository
                .findByPsychiatristProfileIdOrderByStartsAtAsc(practitioner.getId())) {
            responses.add(toResponse(appointment, practitionerUserId));
        }
        return responses;
    }

    // -----------------------------------------------------------------------
    // Clinical notes
    // -----------------------------------------------------------------------

    /**
     * Writes or replaces the note for a session.
     *
     * <p>One note per appointment, enforced by a unique constraint, so writing
     * again updates rather than adding a second. A session with two notes has
     * no answer to "which one is the record?".
     */
    @Transactional
    public ClinicalNoteResponse saveNote(UUID practitionerUserId,
                                         UUID appointmentId,
                                         ClinicalNoteRequest request) {

        Appointment appointment = loadForPractitioner(practitionerUserId, appointmentId);

        AppointmentNote note = appointmentNoteRepository.findByAppointmentId(appointmentId)
                .orElseGet(() -> {
                    AppointmentNote fresh = new AppointmentNote();
                    fresh.setAppointmentId(appointmentId);
                    fresh.setAuthorUserId(practitionerUserId);
                    return fresh;
                });

        // Only the original author may edit. If a practitioner ever transfers
        // a patient, the new practitioner writes their own note rather than
        // editing somebody else's clinical record.
        if (!note.getAuthorUserId().equals(practitionerUserId)) {
            throw new ForbiddenException("Only the author can edit this note.");
        }

        note.setBodyEncrypted(fieldEncryptionService.encrypt(request.body()));
        note.setUpdatedAt(Instant.now());

        boolean wasShared = note.isSharedWithPatient();
        note.setSharedWithPatient(request.shareWithPatient());
        if (request.shareWithPatient() && !wasShared) {
            note.setSharedAt(Instant.now());
        }
        if (!request.shareWithPatient()) {
            note.setSharedAt(null);
        }

        appointmentNoteRepository.save(note);

        auditLogWriter.record(practitionerUserId, AuditActions.CLINICAL_NOTE_SAVED,
                "APPOINTMENT", appointmentId, null,
                Map.of("sharedWithPatient", request.shareWithPatient()), null);

        // The practitioner just typed this text, so there is nothing to
        // withhold - but it is still sent back through the same metadata
        // helper so there is exactly one place that shapes this response.
        return toNoteMetadataOnly(note, appointmentId);
    }

    /**
     * Reads a session's note.
     *
     * <p>Two people can be entitled to this: the practitioner who wrote it, and
     * the patient, but only if the practitioner shared it. Everyone else gets a
     * 403 - including administrators, who hold no permission that reaches this
     * method.
     *
     * <p>Every successful read writes a row to
     * {@code appointment_note_access_log}, before the text is returned.
     */
    @Transactional
    public ClinicalNoteResponse readNote(UUID callerUserId, UUID appointmentId, String ipAddress) {

        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that booking."));

        AppointmentNote note = appointmentNoteRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> new NotFoundException("There's no note for this session yet."));

        boolean isAuthor = note.getAuthorUserId().equals(callerUserId);
        boolean isPatientWithSharedNote = appointment.getPatientUserId().equals(callerUserId)
                && note.isSharedWithPatient();

        if (!isAuthor && !isPatientWithSharedNote) {
            throw new ForbiddenException("This note isn't shared with you.");
        }

        // Logged before returning, so the log cannot be missing for a read that
        // succeeded.
        AppointmentNoteAccessLog accessEntry = new AppointmentNoteAccessLog();
        accessEntry.setAppointmentNoteId(note.getId());
        accessEntry.setViewerUserId(callerUserId);
        accessEntry.setIpAddress(ipAddress);
        noteAccessLogRepository.save(accessEntry);

        ClinicalNoteResponse withoutBody = toNoteMetadataOnly(note, appointmentId);
        return withBody(withoutBody, fieldEncryptionService.decrypt(note.getBodyEncrypted()));
    }

    /** Who has opened this note, shown to the practitioner who wrote it. */
    @Transactional(readOnly = true)
    public List<NoteAccessLogEntry> noteAccessHistory(UUID practitionerUserId, UUID appointmentId) {

        AppointmentNote note = appointmentNoteRepository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> new NotFoundException("There's no note for this session yet."));

        if (!note.getAuthorUserId().equals(practitionerUserId)) {
            throw new ForbiddenException("Only the author can see who read this note.");
        }

        List<NoteAccessLogEntry> history = new ArrayList<>();
        for (AppointmentNoteAccessLog entry
                : noteAccessLogRepository.findByAppointmentNoteIdOrderByViewedAtDesc(note.getId())) {

            String viewerName = userRepository.findById(entry.getViewerUserId())
                    .map(User::getDisplayName)
                    .orElse("Deleted account");

            history.add(new NoteAccessLogEntry(viewerName, entry.getViewedAt().toString()));
        }
        return history;
    }

    // -----------------------------------------------------------------------
    // Shared helpers
    // -----------------------------------------------------------------------

    /** Loads a booking and checks the caller is the practitioner on it. */
    private Appointment loadForPractitioner(UUID practitionerUserId, UUID appointmentId) {

        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that booking."));

        if (!isPractitionerFor(appointment, practitionerUserId)) {
            throw new ForbiddenException("This isn't your booking.");
        }
        return appointment;
    }

    private boolean isPractitionerFor(Appointment appointment, UUID userId) {
        return psychiatristProfileRepository.findById(appointment.getPsychiatristProfileId())
                .map(profile -> profile.getUserId().equals(userId))
                .orElse(false);
    }

    private AppointmentResponse toResponse(Appointment appointment, UUID viewerUserId) {

        Optional<PsychiatristProfile> practitioner =
                psychiatristProfileRepository.findById(appointment.getPsychiatristProfileId());

        String practitionerName = practitioner
                .flatMap(profile -> userRepository.findById(profile.getUserId()))
                .map(User::getDisplayName)
                .orElse("Unknown practitioner");

        String patientName = userRepository.findById(appointment.getPatientUserId())
                .map(User::getDisplayName)
                .orElse("Unknown patient");

        Optional<AppointmentNote> note =
                appointmentNoteRepository.findByAppointmentId(appointment.getId());

        boolean joinable = isJoinableNow(appointment);

        return new AppointmentResponse(
                appointment.getId(),
                appointment.getPsychiatristProfileId(),
                practitionerName,
                appointment.getPatientUserId(),
                patientName,
                appointment.getStartsAt(),
                appointment.getEndsAt(),
                appointment.getStatus().name(),
                appointment.getPriceCents(),
                appointment.getCurrency(),
                appointment.getPatientNote(),
                // The URL is only handed out inside the join window. Outside
                // it, the field is null rather than a link that works early.
                joinable && appointment.getVideoRoomName() != null
                        ? videoCallProvider.joinUrlFor(appointment.getVideoRoomName())
                        : null,
                joinable,
                appointment.getCancellationReason(),
                note.isPresent(),
                note.map(AppointmentNote::isSharedWithPatient).orElse(false));
    }

    /**
     * Whether the join button should work right now.
     *
     * <p>Confirmed, and inside a window from ten minutes before the start to
     * thirty minutes after the end.
     */
    private boolean isJoinableNow(Appointment appointment) {

        if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            return false;
        }

        Instant now = Instant.now();
        Instant opensAt = appointment.getStartsAt().minus(JOIN_WINDOW_BEFORE);
        Instant closesAt = appointment.getEndsAt().plus(JOIN_WINDOW_AFTER);

        return now.isAfter(opensAt) && now.isBefore(closesAt);
    }

    /**
     * Builds a note response with everything EXCEPT the clinical text.
     *
     * <p>Named for what it leaves out on purpose. An earlier version of this
     * was called {@code toNoteResponse}, which read like the complete thing
     * and meant a caller had to already know that the most important field
     * came back null. Both failure modes were silent: forget to add the body
     * and the practitioner sees an empty note, forget to strip it and it goes
     * to someone who should not have it.
     *
     * <p>Callers who have checked entitlement and written an access-log row
     * pass the result through {@link #withBody}.
     */
    private ClinicalNoteResponse toNoteMetadataOnly(AppointmentNote note, UUID appointmentId) {
        return new ClinicalNoteResponse(
                note.getId(),
                appointmentId,
                null,
                note.isSharedWithPatient(),
                note.getCreatedAt(),
                note.getUpdatedAt(),
                noteAccessLogRepository.findByAppointmentNoteIdOrderByViewedAtDesc(note.getId())
                        .size());
    }

    /**
     * Returns a copy of a note response with the clinical text filled in.
     *
     * <p>Exists so the read path reads as two obvious steps - check, then
     * reveal - instead of a seven-argument constructor call that a reader has
     * to diff against the record definition to understand.
     */
    private ClinicalNoteResponse withBody(ClinicalNoteResponse metadataOnly, String body) {
        return new ClinicalNoteResponse(
                metadataOnly.id(),
                metadataOnly.appointmentId(),
                body,
                metadataOnly.sharedWithPatient(),
                metadataOnly.createdAt(),
                metadataOnly.updatedAt(),
                metadataOnly.readCount());
    }

    private String blankToNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.trim();
    }
}
