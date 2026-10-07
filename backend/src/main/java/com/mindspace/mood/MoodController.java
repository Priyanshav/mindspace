package com.mindspace.mood;

import com.mindspace.mood.dto.LogMoodRequest;
import com.mindspace.common.dto.StatusResponse;
import com.mindspace.mood.dto.MoodEntryResponse;
import com.mindspace.mood.dto.TodaysMoodResponse;
import com.mindspace.mood.dto.MoodInsightsResponse;
import com.mindspace.mood.dto.MoodShareResponse;
import com.mindspace.mood.dto.WeeklyMoodResponse;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The mood check-in endpoints.
 *
 * <p>Every method carries a {@code @PreAuthorize} with an explicit permission.
 * None of them accept a user id from the caller for their own data - the id
 * always comes from the verified access token. An endpoint that took
 * {@code ?userId=} would let any signed-in user read anyone's mood history by
 * changing a number in the URL, which is the single most common way this kind
 * of data leaks.
 */
@RestController
@RequestMapping("/api/mood")
@Tag(name = "Mood tracking")
public class MoodController {

    private final MoodService moodService;

    public MoodController(MoodService moodService) {
        this.moodService = moodService;
    }

    @PostMapping("/today")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_WRITE_OWN + "')")
    @Operation(summary = "Check in for today",
            description = "Records today's mood. The date comes from the user's own timezone. "
                    + "Returns 409 MOOD_ALREADY_LOGGED if today is already recorded.")
    public ResponseEntity<MoodEntryResponse> checkIn(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody LogMoodRequest request) {

        MoodEntryResponse created = moodService.logTodaysMood(caller.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/today")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_WRITE_OWN + "')")
    @Operation(summary = "Edit today's check-in",
            description = "Only today's entry can be edited. Earlier entries are immutable.")
    public ResponseEntity<MoodEntryResponse> editToday(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody LogMoodRequest request) {

        return ResponseEntity.ok(moodService.updateTodaysEntry(caller.id(), request));
    }

    /**
     * Whether the user has checked in yet today.
     *
     * <p>Returns 200 with {@code logged: false} rather than a 404 when there is
     * no entry. "You have not checked in yet" is a normal, expected state that
     * the home screen asks about on every load, and turning it into an error
     * would fill the logs and the browser console with noise.
     */
    @GetMapping("/today")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_READ_OWN + "')")
    @Operation(summary = "Today's check-in, if there is one")
    public ResponseEntity<TodaysMoodResponse> today(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(moodService.todaysEntry(caller.id())
                .map(TodaysMoodResponse::of)
                .orElseGet(TodaysMoodResponse::notLoggedYet));
    }

    @GetMapping("/week")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_READ_OWN + "')")
    @Operation(summary = "A Monday-to-Sunday week of mood data",
            description = "Always returns exactly seven days in order, with nulls for days "
                    + "that were not logged. Omit weekOf for the current week.")
    public ResponseEntity<WeeklyMoodResponse> week(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekOf) {

        return ResponseEntity.ok(moodService.weekFor(caller.id(), weekOf));
    }

    @GetMapping("/insights")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_READ_OWN + "')")
    @Operation(summary = "Streaks and week-on-week averages")
    public ResponseEntity<MoodInsightsResponse> insights(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(moodService.insightsFor(caller.id()));
    }

    // -----------------------------------------------------------------------
    // Sharing
    // -----------------------------------------------------------------------

    @GetMapping("/shares")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_SHARE_OWN + "')")
    @Operation(summary = "Practitioners who can see my mood history")
    public ResponseEntity<List<MoodShareResponse>> shares(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(moodService.activeSharesFor(caller.id()));
    }

    @PostMapping("/shares/{psychiatristProfileId}")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_SHARE_OWN + "')")
    @Operation(summary = "Start sharing my mood history with a practitioner")
    public ResponseEntity<MoodShareResponse> share(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID psychiatristProfileId) {

        return ResponseEntity.ok(moodService.shareWith(caller.id(), psychiatristProfileId));
    }

    @DeleteMapping("/shares/{psychiatristProfileId}")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_SHARE_OWN + "')")
    @Operation(summary = "Stop sharing my mood history",
            description = "Takes effect immediately. Past sharing is kept in the audit log.")
    public ResponseEntity<StatusResponse> stopSharing(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID psychiatristProfileId) {

        moodService.stopSharingWith(caller.id(), psychiatristProfileId);
        return ResponseEntity.ok(new StatusResponse("SHARING_STOPPED"));
    }

    /**
     * A practitioner reading a patient's shared week.
     *
     * <p>This is the one mood endpoint that takes another user's id, so it is
     * also the one with the most checks behind it: the permission below, plus a
     * verified-practitioner check and a live-share check inside the service,
     * plus an audit entry for every read.
     */
    @GetMapping("/patients/{patientUserId}/week")
    @PreAuthorize("hasAuthority('" + Permissions.MOOD_READ_GRANTED + "')")
    @Operation(summary = "A patient's shared mood week",
            description = "Requires the patient to have granted access and not withdrawn it. "
                    + "Every read is recorded in the audit log.")
    public ResponseEntity<WeeklyMoodResponse> patientWeek(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID patientUserId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekOf) {

        return ResponseEntity.ok(moodService.patientWeekFor(caller.id(), patientUserId, weekOf));
    }
}
