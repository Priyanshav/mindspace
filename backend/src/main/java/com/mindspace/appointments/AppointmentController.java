package com.mindspace.appointments;

import com.mindspace.appointments.dto.AppointmentResponse;
import com.mindspace.appointments.dto.CancelAppointmentRequest;
import com.mindspace.appointments.dto.NoteAccessLogEntry;
import com.mindspace.appointments.dto.RecordOutcomeRequest;
import com.mindspace.appointments.dto.RejectAppointmentRequest;
import com.mindspace.appointments.dto.SavedPatternResponse;
import com.mindspace.common.dto.StatusResponse;
import com.mindspace.appointments.dto.AvailabilityRuleResponse;
import com.mindspace.appointments.dto.AvailabilityRuleRequest;
import com.mindspace.appointments.dto.BookAppointmentRequest;
import com.mindspace.appointments.dto.ClinicalNoteRequest;
import com.mindspace.appointments.dto.ClinicalNoteResponse;
import com.mindspace.appointments.dto.DayAvailability;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Booking, managing and writing up sessions.
 *
 * <p>The clinical note endpoints at the bottom require
 * {@code clinicalnote:*} permissions, which are held only by verified
 * practitioners and - for reading a shared note - by patients. No
 * administrative role holds any of them.
 */
@RestController
@RequestMapping("/api/appointments")
@Tag(name = "Appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final AvailabilityService availabilityService;

    public AppointmentController(AppointmentService appointmentService,
                                 AvailabilityService availabilityService) {
        this.appointmentService = appointmentService;
        this.availabilityService = availabilityService;
    }

    // -----------------------------------------------------------------------
    // Looking for a slot
    // -----------------------------------------------------------------------

    @GetMapping("/availability/{psychiatristProfileId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "A practitioner's bookable slots",
            description = "Taken slots are included and marked unavailable, so the patient can "
                    + "see the practitioner works then. Defaults to the next two weeks.")
    public ResponseEntity<List<DayAvailability>> availability(
            @PathVariable UUID psychiatristProfileId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ResponseEntity.ok(
                availabilityService.calendarFor(psychiatristProfileId, from, to));
    }

    // -----------------------------------------------------------------------
    // As a patient
    // -----------------------------------------------------------------------

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_WRITE_OWN + "')")
    @Operation(summary = "Book a session",
            description = "Returns 409 SLOT_TAKEN if somebody booked the slot first. "
                    + "The session length and price come from the practitioner's profile.")
    public ResponseEntity<AppointmentResponse> book(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody BookAppointmentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(appointmentService.book(caller.id(), request));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_READ_OWN + "')")
    @Operation(summary = "My bookings, as a patient")
    public ResponseEntity<List<AppointmentResponse>> mine(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(appointmentService.forPatient(caller.id()));
    }

    @PostMapping("/{appointmentId}/cancel")
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_READ_OWN + "')")
    @Operation(summary = "Cancel a session",
            description = "Either the patient or the practitioner can cancel. "
                    + "The record keeps who did it and why.")
    public ResponseEntity<AppointmentResponse> cancel(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody(required = false) CancelAppointmentRequest request) {

        // required = false, so an empty POST body is allowed and means "no
        // reason given". Hence the null check before reading the field.
        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(appointmentService.cancel(caller.id(), appointmentId, reason));
    }

    // -----------------------------------------------------------------------
    // As a practitioner
    // -----------------------------------------------------------------------

    @GetMapping("/diary")
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_MANAGE_OWN + "')")
    @Operation(summary = "My diary, as a practitioner")
    public ResponseEntity<List<AppointmentResponse>> diary(
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(appointmentService.forPractitioner(caller.id()));
    }

    @PostMapping("/{appointmentId}/confirm")
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_MANAGE_OWN + "')")
    @Operation(summary = "Accept a booking",
            description = "Creates the video room. The join link only works near the start time.")
    public ResponseEntity<AppointmentResponse> confirm(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId) {
        return ResponseEntity.ok(appointmentService.confirm(caller.id(), appointmentId));
    }

    @PostMapping("/{appointmentId}/reject")
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_MANAGE_OWN + "')")
    @Operation(summary = "Decline a booking", description = "Frees the slot again.")
    public ResponseEntity<AppointmentResponse> reject(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody(required = false) RejectAppointmentRequest request) {

        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(appointmentService.reject(caller.id(), appointmentId, reason));
    }

    @PostMapping("/{appointmentId}/outcome")
    @PreAuthorize("hasAuthority('" + Permissions.APPOINTMENT_MANAGE_OWN + "')")
    @Operation(summary = "Mark a session finished or a no-show")
    public ResponseEntity<AppointmentResponse> outcome(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody RecordOutcomeRequest request) {

        return ResponseEntity.ok(appointmentService.markOutcome(
                caller.id(), appointmentId, request.patientAttended()));
    }

    // -----------------------------------------------------------------------
    // Availability, as a practitioner
    // -----------------------------------------------------------------------

    @GetMapping("/availability/mine")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_PROFILE_WRITE_OWN + "')")
    @Operation(summary = "My weekly working pattern")
    public ResponseEntity<List<AvailabilityRuleResponse>> myPattern(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        List<AvailabilityRuleResponse> rules = new java.util.ArrayList<>();
        for (AvailabilityRule rule : availabilityService.weeklyPatternForUser(caller.id())) {
            rules.add(new AvailabilityRuleResponse(
                    rule.getId(),
                    rule.getDayOfWeek(),
                    rule.getStartTime().toString(),
                    rule.getEndTime().toString(),
                    rule.getSlotMinutes(),
                    rule.getTimezone()));
        }
        return ResponseEntity.ok(rules);
    }

    @PutMapping("/availability/mine")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_PROFILE_WRITE_OWN + "')")
    @Operation(summary = "Replace my weekly working pattern",
            description = "Send the complete pattern. Anything omitted is removed. "
                    + "Existing bookings are never touched.")
    public ResponseEntity<SavedPatternResponse> setPattern(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody List<AvailabilityRuleRequest> rules) {

        int saved = availabilityService.replaceWeeklyPattern(caller.id(), rules).size();
        return ResponseEntity.ok(new SavedPatternResponse("PATTERN_SAVED", saved));
    }

    @PostMapping("/availability/block")
    @PreAuthorize("hasAuthority('" + Permissions.PSYCHIATRIST_PROFILE_WRITE_OWN + "')")
    @Operation(summary = "Block out time",
            description = "Omit the times to block the whole day. Overrides the weekly pattern.")
    public ResponseEntity<StatusResponse> block(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime to,
            @RequestParam(required = false) String note) {

        availabilityService.blockTime(caller.id(), date, from, to, note);
        return ResponseEntity.ok(new StatusResponse("TIME_BLOCKED"));
    }

    // -----------------------------------------------------------------------
    // Clinical notes
    // -----------------------------------------------------------------------

    @PutMapping("/{appointmentId}/note")
    @PreAuthorize("hasAuthority('" + Permissions.CLINICALNOTE_WRITE_OWN + "')")
    @Operation(summary = "Write up a session",
            description = "Encrypted before storage. One note per session; writing again "
                    + "replaces it. Only the author can edit.")
    public ResponseEntity<ClinicalNoteResponse> saveNote(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId,
            @Valid @RequestBody ClinicalNoteRequest request) {

        return ResponseEntity.ok(
                appointmentService.saveNote(caller.id(), appointmentId, request));
    }

    /**
     * Reads a session's note.
     *
     * <p>Allowed for the practitioner who wrote it, and for the patient if it
     * was shared with them. Every read is recorded. There is no administrative
     * permission that reaches this endpoint.
     */
    @GetMapping("/{appointmentId}/note")
    @PreAuthorize("hasAuthority('" + Permissions.CLINICALNOTE_READ_OWN + "')"
            + " or hasAuthority('" + Permissions.CLINICALNOTE_READ_SHARED + "')")
    @Operation(summary = "Read a session note",
            description = "The author always may. The patient may only if it was shared. "
                    + "Every read is written to the note access log.")
    public ResponseEntity<ClinicalNoteResponse> readNote(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId,
            HttpServletRequest httpRequest) {

        return ResponseEntity.ok(appointmentService.readNote(
                caller.id(), appointmentId, httpRequest.getRemoteAddr()));
    }

    @GetMapping("/{appointmentId}/note/access-log")
    @PreAuthorize("hasAuthority('" + Permissions.CLINICALNOTE_WRITE_OWN + "')")
    @Operation(summary = "Who has opened this note",
            description = "Visible to the practitioner who wrote it, so unexpected access "
                    + "is something they can see for themselves.")
    public ResponseEntity<List<NoteAccessLogEntry>> accessLog(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID appointmentId) {

        return ResponseEntity.ok(
                appointmentService.noteAccessHistory(caller.id(), appointmentId));
    }
}
