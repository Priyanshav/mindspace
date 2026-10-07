package com.mindspace.notifications;

import com.mindspace.notifications.dto.NotificationPage;
import com.mindspace.notifications.dto.NotificationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Creates and reads in-app notifications.
 *
 * <h2>Why sending a notification never fails the thing that triggered it</h2>
 *
 * <p>{@link #notifyUser} runs in its own transaction and swallows its own
 * errors. That is unusual enough to justify.
 *
 * <p>A notification is a side effect of something else - an appointment being
 * confirmed, a subscription starting. If writing the notification row threw,
 * the confirmation would roll back, and a doctor would see "something went
 * wrong" for an appointment that was clinically fine. The tail must not wag the
 * dog: the appointment matters, the bell icon does not.
 *
 * <p>So failures here are logged at ERROR and dropped. That is a deliberate
 * choice to lose a notification rather than lose the action it describes.
 *
 * <p>Note the contrast with {@link com.mindspace.chat.SafetyEventRecorder},
 * which also runs in its own transaction but must never be lost. Same
 * mechanism, opposite reason: one is separated so it survives a failure, the
 * other so it cannot cause one.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    /** How many notifications the bell menu asks for at a time. */
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    // -----------------------------------------------------------------------
    // Creating
    // -----------------------------------------------------------------------

    /**
     * Sends one notification.
     *
     * <p>Remember that {@code title} and {@code body} must be safe to read on a
     * lock screen. See {@link Notification} for what that rules out.
     *
     * @param userId  who to notify
     * @param type    one of {@link NotificationTypes}
     * @param title   one short line
     * @param body    optional detail, may be null
     * @param linkUrl a relative path such as "/appointments", may be null
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyUser(UUID userId, String type, String title, String body, String linkUrl) {
        try {
            Notification notification = new Notification();
            notification.setUserId(userId);
            notification.setType(type);
            notification.setTitle(title);
            notification.setBody(body);
            notification.setLinkUrl(linkUrl);
            notificationRepository.saveAndFlush(notification);
        } catch (Exception ex) {
            // Logged, not rethrown. See the class comment.
            log.error("Could not create a {} notification for user {}", type, userId, ex);
        }
    }

    // -----------------------------------------------------------------------
    // Reading
    // -----------------------------------------------------------------------

    /** The caller's own notifications, newest first. */
    @Transactional(readOnly = true)
    public NotificationPage forUser(UUID userId, int page) {

        Page<Notification> found = notificationRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(0, page), DEFAULT_PAGE_SIZE));

        List<NotificationResponse> responses = new ArrayList<>();
        for (Notification notification : found.getContent()) {
            responses.add(toResponse(notification));
        }

        return new NotificationPage(
                responses,
                notificationRepository.countByUserIdAndReadAtIsNull(userId),
                found.hasNext());
    }

    /** Just the badge number, for polling cheaply. */
    @Transactional(readOnly = true)
    public long unreadCountFor(UUID userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    // -----------------------------------------------------------------------
    // Marking as read
    // -----------------------------------------------------------------------

    /**
     * Marks one notification read.
     *
     * <p>The ownership check is a filter on the query rather than a load and
     * compare: a notification belonging to somebody else simply is not found,
     * so this cannot be used to discover whether an id exists.
     */
    @Transactional
    public void markRead(UUID userId, UUID notificationId) {

        notificationRepository.findById(notificationId)
                .filter(notification -> notification.getUserId().equals(userId))
                .ifPresent(notification -> {
                    if (notification.getReadAt() == null) {
                        notification.setReadAt(Instant.now());
                        notificationRepository.save(notification);
                    }
                });
    }

    /** Marks everything read. Returns how many changed. */
    @Transactional
    public int markAllRead(UUID userId) {
        return notificationRepository.markAllReadForUser(userId, Instant.now());
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getLinkUrl(),
                notification.getReadAt() != null,
                notification.getCreatedAt());
    }
}
