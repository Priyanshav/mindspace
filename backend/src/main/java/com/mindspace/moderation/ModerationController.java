package com.mindspace.moderation;

import com.mindspace.moderation.dto.ApplyModerationActionRequest;
import com.mindspace.moderation.dto.ModerationActionResponse;
import com.mindspace.moderation.dto.ModerationQueueItem;
import com.mindspace.moderation.dto.ModerationStatsResponse;
import com.mindspace.moderation.dto.ReviewSafetyEventRequest;
import com.mindspace.moderation.dto.SafetyEventResponse;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * The moderator's tools.
 *
 * <p>Two queues, deliberately separate. {@code /queue} is "should this content
 * be here?". {@code /safety-events} is "is this person all right?". They are
 * read by the same people and they are not the same job, and merging them means
 * the second one waits behind arguments about spam.
 *
 * <p>Note that {@code /safety-events} needs its own permission,
 * {@link Permissions#SAFETY_EVENTS_READ}, rather than reusing the content queue
 * permission. Seeing that a named user showed signs of crisis is more sensitive
 * than seeing a reported post, so it is possible to grant one without the other.
 */
@RestController
@RequestMapping("/api/moderation")
@Tag(name = "Moderation")
public class ModerationController {

    private final ModerationService moderationService;

    public ModerationController(ModerationService moderationService) {
        this.moderationService = moderationService;
    }

    // -----------------------------------------------------------------------
    // Content queue
    // -----------------------------------------------------------------------

    @GetMapping("/queue")
    @PreAuthorize("hasAuthority('" + Permissions.MODERATION_QUEUE_READ + "')")
    @Operation(summary = "Content waiting for a decision, oldest first",
            description = "Includes the content itself so a decision can be made without "
                    + "clicking through, plus how many people reported it.")
    public ResponseEntity<List<ModerationQueueItem>> queue() {
        return ResponseEntity.ok(moderationService.openQueue());
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('" + Permissions.MODERATION_QUEUE_READ + "')")
    @Operation(summary = "Queue sizes for the dashboard")
    public ResponseEntity<ModerationStatsResponse> stats() {
        return ResponseEntity.ok(moderationService.stats());
    }

    /**
     * Applies a decision.
     *
     * <p>Returns 403 for SUSPEND unless the caller also holds
     * {@link Permissions#USER_SUSPEND}, which moderators do not. That is
     * intentional and the error message says so - see
     * {@code ModerationService.requirePermissionForAction}.
     */
    @PostMapping("/actions")
    @PreAuthorize("hasAuthority('" + Permissions.MODERATION_ACTION_APPLY + "')")
    @Operation(summary = "Remove, restore, warn, suspend or dismiss",
            description = "The reason is required and must be at least a sentence, because it "
                    + "is what an appeal is answered from. SUSPEND additionally requires "
                    + "the user:suspend permission.")
    public ResponseEntity<ModerationActionResponse> applyAction(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody ApplyModerationActionRequest request) {

        return ResponseEntity.ok(moderationService.applyAction(caller, request));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('" + Permissions.MODERATION_QUEUE_READ + "')")
    @Operation(summary = "Every decision ever made about one item",
            description = "Shown next to a queue item so a moderator can see it has been "
                    + "removed and restored twice before deciding again.")
    public ResponseEntity<List<ModerationActionResponse>> history(
            @RequestParam String targetType,
            @RequestParam UUID targetId) {

        return ResponseEntity.ok(moderationService.historyFor(targetType, targetId));
    }

    // -----------------------------------------------------------------------
    // Safety queue
    // -----------------------------------------------------------------------

    @GetMapping("/safety-events")
    @PreAuthorize("hasAuthority('" + Permissions.SAFETY_EVENTS_READ + "')")
    @Operation(summary = "Crisis signals nobody has reviewed",
            description = "Contains who, when and how severe. It deliberately does not "
                    + "contain what the person wrote.")
    public ResponseEntity<List<SafetyEventResponse>> safetyEvents() {
        return ResponseEntity.ok(moderationService.openSafetyQueue());
    }

    @GetMapping("/safety-events/user/{userId}")
    @PreAuthorize("hasAuthority('" + Permissions.SAFETY_EVENTS_READ + "')")
    @Operation(summary = "One user's safety history",
            description = "Three events in a week is a very different picture from one "
                    + "event in a year, so the pattern is available.")
    public ResponseEntity<List<SafetyEventResponse>> safetyHistory(@PathVariable UUID userId) {
        return ResponseEntity.ok(moderationService.safetyHistoryFor(userId));
    }

    @PostMapping("/safety-events/{eventId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.SAFETY_EVENTS_READ + "')")
    @Operation(summary = "Record that a human handled a safety event",
            description = "The note is required. Reviewing an already-reviewed event appends "
                    + "to the note rather than overwriting it.")
    public ResponseEntity<SafetyEventResponse> reviewSafetyEvent(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID eventId,
            @Valid @RequestBody ReviewSafetyEventRequest request) {

        return ResponseEntity.ok(moderationService.reviewSafetyEvent(caller, eventId, request));
    }
}
