package com.mindspace.notifications;

import com.mindspace.notifications.dto.MarkAllReadResponse;
import com.mindspace.notifications.dto.NotificationPage;
import com.mindspace.notifications.dto.UnreadCountResponse;
import com.mindspace.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * The notification bell.
 *
 * <p>These are the only endpoints in the API guarded by
 * {@code isAuthenticated()} rather than a named permission, and that is
 * deliberate rather than an oversight. Every account has notifications,
 * including a pending practitioner waiting on their application - who is the
 * person most in need of being told the outcome. Inventing a
 * {@code notification:read:own} permission would mean it had to be granted to
 * all six roles, which is a permission that carries no information.
 *
 * <p>Every method still scopes to the caller's own id from the token, so there
 * is no way to read another user's notifications.
 */
@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "The caller's notifications, newest first")
    public ResponseEntity<NotificationPage> list(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @RequestParam(defaultValue = "0") int page) {

        return ResponseEntity.ok(notificationService.forUser(caller.id(), page));
    }

    /**
     * Just the unread count.
     *
     * <p>A separate, tiny endpoint because the badge is polled on a timer and
     * the full list is not needed to draw a number.
     */
    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "How many unread notifications the caller has")
    public ResponseEntity<UnreadCountResponse> unreadCount(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(
                new UnreadCountResponse(notificationService.unreadCountFor(caller.id())));
    }

    @PostMapping("/{notificationId}/read")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark one notification as read")
    public ResponseEntity<Void> markRead(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID notificationId) {

        notificationService.markRead(caller.id(), notificationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark every notification as read")
    public ResponseEntity<MarkAllReadResponse> markAllRead(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(
                new MarkAllReadResponse(notificationService.markAllRead(caller.id())));
    }
}
