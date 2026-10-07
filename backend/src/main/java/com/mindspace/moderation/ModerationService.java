package com.mindspace.moderation;

import com.mindspace.chat.SafetyEvent;
import com.mindspace.chat.SafetyEventRepository;
import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.moderation.dto.ApplyModerationActionRequest;
import com.mindspace.moderation.dto.ModerationActionResponse;
import com.mindspace.moderation.dto.ModerationQueueItem;
import com.mindspace.moderation.dto.ModerationStatsResponse;
import com.mindspace.moderation.dto.ReviewSafetyEventRequest;
import com.mindspace.moderation.dto.SafetyEventResponse;
import com.mindspace.notifications.NotificationService;
import com.mindspace.notifications.NotificationTypes;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import com.mindspace.social.Comment;
import com.mindspace.social.CommentRepository;
import com.mindspace.social.ModerationStatus;
import com.mindspace.social.Post;
import com.mindspace.social.PostRepository;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import com.mindspace.users.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The moderation queue and the decisions made from it.
 *
 * <h2>The four rules this class exists to enforce</h2>
 *
 * <p><b>1. A moderator cannot reach clinical data.</b> Every target type goes
 * through {@link ModerationTargets}, which is a whitelist of four things. See
 * that class - it is short and it is the most important part of this module.
 *
 * <p><b>2. Removing content is not deleting it.</b> A removal sets the
 * moderation status, and the row stays. That is what makes a mistaken removal
 * reversible with a RESTORE, and it keeps "the author deleted this" and "a
 * moderator removed this" as separate, distinguishable facts - which matters
 * when a user asks why their post vanished.
 *
 * <p><b>3. Suspending an account is not a moderator's job.</b> SUSPEND is
 * checked against {@link Permissions#USER_SUSPEND}, which moderators do not
 * hold. Explained at {@link #requirePermissionForAction}.
 *
 * <p><b>4. Every decision is explained, and the explanation is kept.</b> The
 * reason is required, has a minimum length, and is written to an immutable
 * action row plus the audit log.
 *
 * <h2>What this class does not do</h2>
 *
 * <p>It does not send the user the moderator's reason. They are told what
 * happened and which rule was involved, not the internal note. Moderator notes
 * are written for other moderators and for appeals; showing them verbatim would
 * make moderators write them defensively, or not at all.
 */
@Service
public class ModerationService {

    private static final Logger log = LoggerFactory.getLogger(ModerationService.class);

    /** How much of a post or comment goes in the queue list. */
    private static final int PREVIEW_LENGTH = 400;

    private final ModerationFlagRepository moderationFlagRepository;
    private final ReportRepository reportRepository;
    private final ModerationActionRepository moderationActionRepository;
    private final SafetyEventRepository safetyEventRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditLogWriter auditLogWriter;

    public ModerationService(ModerationFlagRepository moderationFlagRepository,
                             ReportRepository reportRepository,
                             ModerationActionRepository moderationActionRepository,
                             SafetyEventRepository safetyEventRepository,
                             PostRepository postRepository,
                             CommentRepository commentRepository,
                             UserRepository userRepository,
                             NotificationService notificationService,
                             AuditLogWriter auditLogWriter) {
        this.moderationFlagRepository = moderationFlagRepository;
        this.reportRepository = reportRepository;
        this.moderationActionRepository = moderationActionRepository;
        this.safetyEventRepository = safetyEventRepository;
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.auditLogWriter = auditLogWriter;
    }

    // -----------------------------------------------------------------------
    // The queue
    // -----------------------------------------------------------------------

    /**
     * Everything waiting for a decision, oldest first.
     *
     * <p>Oldest first is a product decision, not laziness. Newest-first queues
     * bury the oldest item forever whenever the platform has a busy week, and
     * the report nobody ever reached is the one that will matter.
     */
    @Transactional(readOnly = true)
    public List<ModerationQueueItem> openQueue() {

        List<ModerationFlag> flags = moderationFlagRepository.findByResolvedAtIsNullOrderByCreatedAtAsc();

        List<ModerationQueueItem> items = new ArrayList<>();
        for (ModerationFlag flag : flags) {
            items.add(toQueueItem(flag));
        }
        return items;
    }

    /** The dashboard counts. */
    @Transactional(readOnly = true)
    public ModerationStatsResponse stats() {
        return new ModerationStatsResponse(
                moderationFlagRepository.countByResolvedAtIsNull(),
                reportRepository.countByStatus("OPEN"),
                safetyEventRepository.countByReviewedAtIsNull());
    }

    /** Every decision ever made about one item, newest first. */
    @Transactional(readOnly = true)
    public List<ModerationActionResponse> historyFor(String targetType, UUID targetId) {

        String checked = ModerationTargets.requireModeratable(targetType);

        List<ModerationAction> actions = moderationActionRepository
                .findByTargetTypeAndTargetIdOrderByCreatedAtDesc(checked, targetId);

        Map<UUID, String> names = namesFor(actions.stream()
                .map(ModerationAction::getModeratorUserId).toList());

        List<ModerationActionResponse> responses = new ArrayList<>();
        for (ModerationAction action : actions) {
            responses.add(toActionResponse(action, names));
        }
        return responses;
    }

    // -----------------------------------------------------------------------
    // Making a decision
    // -----------------------------------------------------------------------

    /**
     * Applies a moderator's decision.
     *
     * <p>The order matters: check permission, check the target is moderatable,
     * change the thing, record the action, resolve the flags, tell the user.
     * The record is written before the notification, so a failure to notify
     * still leaves an accurate account of what was done.
     */
    @Transactional
    public ModerationActionResponse applyAction(AuthenticatedUser moderator,
                                                ApplyModerationActionRequest request) {

        String action = ModerationActions.requireKnown(request.action());
        String targetType = ModerationTargets.requireModeratable(request.targetType());

        requirePermissionForAction(moderator, action);

        // Apply the effect first, so that if the target does not exist we fail
        // before writing a decision about something that is not there.
        UUID affectedUserId = switch (action) {
            case ModerationActions.REMOVE -> hideTarget(targetType, request.targetId());
            case ModerationActions.RESTORE -> restoreTarget(targetType, request.targetId());
            case ModerationActions.SUSPEND -> suspendUser(moderator, targetType, request.targetId());
            case ModerationActions.WARN -> authorOf(targetType, request.targetId());
            case ModerationActions.DISMISS -> authorOf(targetType, request.targetId());
            default -> throw new ForbiddenException("Unhandled action " + action);
        };

        ModerationAction saved = recordAction(moderator.id(), targetType, request.targetId(),
                action, request.reason(), request.flagId());

        resolveFlagsAndReports(targetType, request.targetId(), action);

        tellTheUser(affectedUserId, targetType, action);

        auditLogWriter.record(moderator.id(), auditActionFor(action), targetType, request.targetId(),
                "Moderator applied " + action + ".",
                Map.of("action", action, "reason", request.reason()), null);

        log.info("Moderator {} applied {} to {} {}",
                moderator.id(), action, targetType, request.targetId());

        return toActionResponse(saved, namesFor(List.of(moderator.id())));
    }

    /**
     * Refuses SUSPEND unless the caller can also suspend accounts.
     *
     * <h2>Why suspension is separated from content moderation</h2>
     *
     * <p>Removing a post affects one post. Suspending an account cuts somebody
     * off from their mood history, their upcoming appointment with their
     * psychiatrist, and the chatbot they were talking to at 2am. On this
     * platform that is not a slap on the wrist; it can be the removal of
     * somebody's support at the moment they need it.
     *
     * <p>Moderators are also the role a growing platform hands out most
     * freely - to volunteers, to contractors, to whoever is available at the
     * weekend. So the community-safety job and the cut-off-a-vulnerable-person
     * job are held by different people on purpose:
     * {@link Permissions#MODERATION_ACTION_APPLY} for the first,
     * {@link Permissions#USER_SUSPEND} for the second, and only admins hold
     * both.
     *
     * <p>A moderator who believes an account should go escalates it. That is
     * slower, and it should be.
     */
    private void requirePermissionForAction(AuthenticatedUser moderator, String action) {

        if (!moderator.hasPermission(Permissions.MODERATION_ACTION_APPLY)) {
            throw new ForbiddenException("You don't have permission to moderate content.");
        }

        if (ModerationActions.SUSPEND.equals(action)
                && !moderator.hasPermission(Permissions.USER_SUSPEND)) {
            throw new ForbiddenException(
                    "Suspending an account needs an administrator. Please escalate this "
                            + "with your notes instead - a suspension can cut somebody off "
                            + "from their appointments and their support.");
        }
    }

    // -----------------------------------------------------------------------
    // The effects
    // -----------------------------------------------------------------------

    /**
     * Hides a post or comment.
     *
     * @return the author's user id, so they can be told
     */
    private UUID hideTarget(String targetType, UUID targetId) {

        if (ModerationTargets.POST.equals(targetType)) {
            Post post = loadPost(targetId);
            post.setModerationStatus(ModerationStatus.REJECTED);
            postRepository.save(post);
            return post.getAuthorUserId();
        }

        if (ModerationTargets.COMMENT.equals(targetType)) {
            Comment comment = loadComment(targetId);
            comment.setModerationStatus(ModerationStatus.REJECTED);
            commentRepository.save(comment);
            return comment.getAuthorUserId();
        }

        if (ModerationTargets.CONTENT_ITEM.equals(targetType)) {
            // Library content is handled by the content module, which owns the
            // published_at bookkeeping. Routed rather than reached into, so
            // there is one place that knows how to unpublish something.
            throw new ForbiddenException(
                    "Use the content library review screen to unpublish library content.");
        }

        // USER: there is no such thing as "hiding" a person. The action for an
        // account is SUSPEND, which is deliberately harder to reach.
        throw new ForbiddenException(
                "REMOVE applies to posts and comments. To act on an account, use SUSPEND.");
    }

    /** Puts a post or comment back. */
    private UUID restoreTarget(String targetType, UUID targetId) {

        if (ModerationTargets.POST.equals(targetType)) {
            Post post = loadPost(targetId);
            post.setModerationStatus(ModerationStatus.APPROVED);
            postRepository.save(post);
            return post.getAuthorUserId();
        }

        if (ModerationTargets.COMMENT.equals(targetType)) {
            Comment comment = loadComment(targetId);
            comment.setModerationStatus(ModerationStatus.APPROVED);
            commentRepository.save(comment);
            return comment.getAuthorUserId();
        }

        if (ModerationTargets.USER.equals(targetType)) {
            User user = loadUser(targetId);
            user.setStatus(UserStatus.ACTIVE);
            userRepository.save(user);
            return user.getId();
        }

        throw new ForbiddenException(
                "Use the content library review screen to restore library content.");
    }

    /**
     * Suspends an account.
     *
     * <p>Refuses to suspend the caller. Not because it would be dangerous, but
     * because it is always a mistake: nobody means to lock themselves out, and
     * the click that does it is usually a misread row in a table.
     */
    private UUID suspendUser(AuthenticatedUser moderator, String targetType, UUID targetId) {

        if (!ModerationTargets.USER.equals(targetType)) {
            throw new ForbiddenException("SUSPEND applies to an account, not to a "
                    + targetType.toLowerCase(java.util.Locale.ROOT) + ".");
        }

        if (targetId.equals(moderator.id())) {
            throw new ForbiddenException("You can't suspend your own account.");
        }

        User user = loadUser(targetId);
        user.setStatus(UserStatus.SUSPENDED);
        userRepository.save(user);

        return user.getId();
    }

    /** Who wrote the thing, for a WARN or a DISMISS that changes nothing. */
    private UUID authorOf(String targetType, UUID targetId) {

        if (ModerationTargets.POST.equals(targetType)) {
            return loadPost(targetId).getAuthorUserId();
        }
        if (ModerationTargets.COMMENT.equals(targetType)) {
            return loadComment(targetId).getAuthorUserId();
        }
        if (ModerationTargets.USER.equals(targetType)) {
            return loadUser(targetId).getId();
        }
        // CONTENT_ITEM: no author lookup here, and a warning about library
        // content is issued from the content review screen.
        return null;
    }

    // -----------------------------------------------------------------------
    // Bookkeeping
    // -----------------------------------------------------------------------

    private ModerationAction recordAction(UUID moderatorUserId, String targetType, UUID targetId,
                                          String action, String reason, UUID flagId) {

        ModerationAction row = new ModerationAction();
        row.setModeratorUserId(moderatorUserId);
        row.setTargetType(targetType);
        row.setTargetId(targetId);
        row.setAction(action);
        row.setReason(reason);

        // The flag id is stored on the action only when it answers a report,
        // and reportId is the schema's column. A flag from the automated
        // keyword check has no report behind it, so this stays null.
        if (flagId != null) {
            reportRepository.findById(flagId).ifPresent(report -> row.setReportId(report.getId()));
        }

        return moderationActionRepository.save(row);
    }

    /**
     * Closes the open flags and reports for this item.
     *
     * <p>All of them, not just the one the moderator clicked. Five people
     * reporting the same post is one decision, and leaving four flags open
     * means the next moderator judges the same post again - which is how the
     * same content ends up removed and restored twice in an afternoon.
     */
    private void resolveFlagsAndReports(String targetType, UUID targetId, String action) {

        Instant now = Instant.now();

        for (ModerationFlag flag : moderationFlagRepository
                .findByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId)) {
            if (flag.getResolvedAt() == null) {
                flag.setResolvedAt(now);
                moderationFlagRepository.save(flag);
            }
        }

        String reportStatus = ModerationActions.DISMISS.equals(action) ? "DISMISSED" : "ACTIONED";

        for (Report report : reportRepository
                .findByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId)) {
            if ("OPEN".equals(report.getStatus())) {
                report.setStatus(reportStatus);
                reportRepository.save(report);
            }
        }
    }

    /**
     * Tells the affected user, in plain language, without the internal note.
     *
     * <p>Nothing is sent for a DISMISS. Telling somebody "you were reported and
     * we decided you did nothing wrong" makes them feel watched for no benefit.
     */
    private void tellTheUser(UUID affectedUserId, String targetType, String action) {

        if (affectedUserId == null || ModerationActions.DISMISS.equals(action)) {
            return;
        }

        String thing = ModerationTargets.POST.equals(targetType) ? "post" : "comment";

        switch (action) {
            case ModerationActions.REMOVE -> notificationService.notifyUser(
                    affectedUserId,
                    NotificationTypes.MODERATION_CONTENT_REMOVED,
                    "Your " + thing + " was removed",
                    "A moderator removed your " + thing + " because it didn't meet our "
                            + "community guidelines. You can reply to this from the Support "
                            + "page if you think that's wrong.",
                    "/support");

            case ModerationActions.WARN -> notificationService.notifyUser(
                    affectedUserId,
                    NotificationTypes.MODERATION_WARNING,
                    "A note about our community guidelines",
                    "A moderator has flagged something you posted as being close to the "
                            + "line. Your " + thing + " is still up. Please have a look at "
                            + "the guidelines.",
                    "/guidelines");

            case ModerationActions.RESTORE -> notificationService.notifyUser(
                    affectedUserId,
                    NotificationTypes.MODERATION_CONTENT_REMOVED,
                    "Your " + thing + " is back",
                    "We had another look and put your " + thing + " back. Sorry about that.",
                    null);

            // A suspended account cannot sign in to read a notification, so
            // there is nothing useful to send. The email is sent by the
            // account lifecycle process instead.
            default -> { }
        }
    }

    private String auditActionFor(String action) {
        return ModerationActions.RESTORE.equals(action)
                ? AuditActions.POST_RESTORED
                : AuditActions.POST_REMOVED;
    }

    // -----------------------------------------------------------------------
    // The safety queue
    // -----------------------------------------------------------------------

    /**
     * Crisis signals nobody has looked at, most serious first.
     *
     * <p>A different queue from the content one because it is a different job.
     * Content moderation asks "should this be here?". This asks "is this person
     * all right?", and mixing the two means the second question waits behind
     * arguments about spam.
     */
    @Transactional(readOnly = true)
    public List<SafetyEventResponse> openSafetyQueue() {

        List<SafetyEvent> events =
                safetyEventRepository.findByReviewedAtIsNullOrderBySeverityAscDetectedAtDesc();

        return toSafetyResponses(events);
    }

    /** Every safety event for one user, so a reviewer can see a pattern. */
    @Transactional(readOnly = true)
    public List<SafetyEventResponse> safetyHistoryFor(UUID userId) {
        return toSafetyResponses(safetyEventRepository.findByUserIdOrderByDetectedAtDesc(userId));
    }

    /** Records that a human looked at a safety event and what they did. */
    @Transactional
    public SafetyEventResponse reviewSafetyEvent(AuthenticatedUser reviewer, UUID eventId,
                                                 ReviewSafetyEventRequest request) {

        SafetyEvent event = safetyEventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that safety event."));

        // Not an error to review something twice - two reviewers can open the
        // same queue - but the first reviewer's note is not overwritten
        // silently. The later note is appended so neither is lost.
        if (event.getReviewedAt() != null) {
            event.setReviewerNote(event.getReviewerNote() + "\n\n---\n\n" + request.note());
        } else {
            event.setReviewerNote(request.note());
        }

        event.setReviewedByUserId(reviewer.id());
        event.setReviewedAt(Instant.now());
        safetyEventRepository.save(event);

        auditLogWriter.record(reviewer.id(), AuditActions.SAFETY_EVENT_REVIEWED,
                "SAFETY_EVENT", event.getId());

        return toSafetyResponses(List.of(event)).get(0);
    }

    // -----------------------------------------------------------------------
    // Turning rows into responses
    // -----------------------------------------------------------------------

    private ModerationQueueItem toQueueItem(ModerationFlag flag) {

        String preview = previewOf(flag.getTargetType(), flag.getTargetId());
        UUID authorId = safeAuthorOf(flag.getTargetType(), flag.getTargetId());
        boolean visible = isStillVisible(flag.getTargetType(), flag.getTargetId());

        List<Report> reports = reportRepository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                flag.getTargetType(), flag.getTargetId());

        // LinkedHashSet keeps the reasons in the order they were reported and
        // removes duplicates, so "HARASSMENT, HARASSMENT, SPAM" reads as
        // "HARASSMENT, SPAM".
        LinkedHashSet<String> reasons = new LinkedHashSet<>();
        for (Report report : reports) {
            reasons.add(report.getReasonCode());
        }

        return new ModerationQueueItem(
                flag.getId(),
                flag.getTargetType(),
                flag.getTargetId(),
                flag.getSource(),
                flag.getFlagType(),
                flag.getScore(),
                flag.getCreatedAt(),
                preview,
                authorId,
                authorId == null ? null : namesFor(List.of(authorId)).get(authorId),
                visible,
                reports.size(),
                new ArrayList<>(reasons),
                // The queue is sorted oldest-first, but a self-harm flag needs
                // to jump out visually whatever its position, so the signal is
                // sent to the client rather than left to be inferred.
                "SELF_HARM".equals(flag.getFlagType()) ? "URGENT" : null);
    }

    /** The text being judged, or an explanation of why there is none. */
    private String previewOf(String targetType, UUID targetId) {

        if (ModerationTargets.POST.equals(targetType)) {
            return postRepository.findById(targetId)
                    .map(post -> truncate(post.getCaption()))
                    .orElse("[This post no longer exists.]");
        }
        if (ModerationTargets.COMMENT.equals(targetType)) {
            return commentRepository.findById(targetId)
                    .map(comment -> truncate(comment.getBody()))
                    .orElse("[This comment no longer exists.]");
        }
        if (ModerationTargets.USER.equals(targetType)) {
            return userRepository.findById(targetId)
                    .map(user -> "Account: " + user.getDisplayName() + " (@" + user.getUsername() + ")")
                    .orElse("[This account no longer exists.]");
        }
        return "[Open the content library review screen to see this item.]";
    }

    private String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= PREVIEW_LENGTH ? text : text.substring(0, PREVIEW_LENGTH) + "...";
    }

    /** Like {@link #authorOf} but returns null instead of throwing. */
    private UUID safeAuthorOf(String targetType, UUID targetId) {
        try {
            return authorOf(targetType, targetId);
        } catch (Exception ex) {
            // A flag can outlive its target. The queue must still render.
            return null;
        }
    }

    private boolean isStillVisible(String targetType, UUID targetId) {

        if (ModerationTargets.POST.equals(targetType)) {
            return postRepository.findById(targetId).map(Post::isVisibleInFeeds).orElse(false);
        }
        if (ModerationTargets.COMMENT.equals(targetType)) {
            return commentRepository.findById(targetId)
                    .map(comment -> comment.getDeletedAt() == null
                            && comment.getModerationStatus() == ModerationStatus.APPROVED)
                    .orElse(false);
        }
        if (ModerationTargets.USER.equals(targetType)) {
            return userRepository.findById(targetId)
                    .map(user -> user.getStatus() == UserStatus.ACTIVE)
                    .orElse(false);
        }
        return false;
    }

    private List<SafetyEventResponse> toSafetyResponses(List<SafetyEvent> events) {

        List<UUID> userIds = new ArrayList<>();
        for (SafetyEvent event : events) {
            userIds.add(event.getUserId());
            if (event.getReviewedByUserId() != null) {
                userIds.add(event.getReviewedByUserId());
            }
        }
        Map<UUID, String> names = namesFor(userIds);

        List<SafetyEventResponse> responses = new ArrayList<>();
        for (SafetyEvent event : events) {
            responses.add(new SafetyEventResponse(
                    event.getId(),
                    event.getUserId(),
                    names.getOrDefault(event.getUserId(), "Deleted user"),
                    event.getSource(),
                    event.getSeverity(),
                    event.getActionTaken(),
                    event.getDetectedAt(),
                    event.getReviewedAt(),
                    event.getReviewedByUserId() == null
                            ? null
                            : names.getOrDefault(event.getReviewedByUserId(), "Deleted user"),
                    event.getReviewerNote()));
        }
        return responses;
    }

    private ModerationActionResponse toActionResponse(ModerationAction action,
                                                      Map<UUID, String> names) {
        return new ModerationActionResponse(
                action.getId(),
                action.getTargetType(),
                action.getTargetId(),
                action.getAction(),
                action.getReason(),
                names.getOrDefault(action.getModeratorUserId(), "Deleted user"),
                action.getCreatedAt());
    }

    /**
     * Display names for a batch of user ids, in one query.
     *
     * <p>Missing ids are simply absent from the map, and every caller defaults
     * to "Deleted user". That is the other half of the decision to drop the
     * foreign keys on these tables: the id may point at somebody who has left,
     * and the record still has to read sensibly.
     */
    private Map<UUID, String> namesFor(List<UUID> userIds) {

        Map<UUID, String> names = new HashMap<>();
        if (userIds.isEmpty()) {
            return names;
        }

        for (User user : userRepository.findAllById(new LinkedHashSet<>(userIds))) {
            names.put(user.getId(), user.getDisplayName());
        }
        return names;
    }

    // -----------------------------------------------------------------------
    // Loaders
    // -----------------------------------------------------------------------

    private Post loadPost(UUID postId) {
        Optional<Post> post = postRepository.findById(postId);
        return post.orElseThrow(() -> new NotFoundException("We couldn't find that post."));
    }

    private Comment loadComment(UUID commentId) {
        return commentRepository.findById(commentId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that comment."));
    }

    private User loadUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that account."));
    }
}
