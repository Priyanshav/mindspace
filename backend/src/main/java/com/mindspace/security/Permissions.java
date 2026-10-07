package com.mindspace.security;

/**
 * Every permission code, as constants.
 *
 * <p>Why this class exists: {@code @PreAuthorize} takes a string, and a typo in
 * that string does not fail the build - it fails at runtime, and it usually
 * fails OPEN or closed in a way nobody notices until someone reports it. By
 * referring to a constant, a misspelling becomes a compile error.
 *
 * <p>These values must match the {@code code} column in the permissions table,
 * which is populated by R__reference_data.sql. That file and this class are the
 * two halves of the permission model and should always be edited together.
 *
 * <p>A {@code _OWN} suffix is a reminder, not a mechanism: the permission says
 * the role may perform the action, and the service must still confirm the
 * specific record belongs to the caller. See {@link OwnershipGuard}.
 */
public final class Permissions {

    private Permissions() {
        // Constants only; never instantiated.
    }

    // Feed and social
    public static final String FEED_READ_PUBLIC = "feed:read:public";
    public static final String POST_CREATE = "post:create";
    public static final String POST_UPDATE_OWN = "post:update:own";
    public static final String POST_DELETE_OWN = "post:delete:own";
    public static final String COMMENT_CREATE = "comment:create";
    public static final String COMMENT_DELETE_OWN = "comment:delete:own";
    public static final String LIKE_TOGGLE = "like:toggle";
    public static final String SAVE_TOGGLE = "save:toggle";
    public static final String FOLLOW_TOGGLE = "follow:toggle";
    public static final String REPORT_CREATE = "report:create";

    // Moderation
    public static final String MODERATION_QUEUE_READ = "moderation:queue:read";
    public static final String MODERATION_ACTION_APPLY = "moderation:action:apply";
    public static final String SAFETY_EVENTS_READ = "safety:events:read";

    // Psychiatrist lifecycle
    public static final String PSYCHIATRIST_APPLICATION_SUBMIT = "psychiatrist:application:submit";
    public static final String PSYCHIATRIST_VERIFICATION_DECIDE = "psychiatrist:verification:decide";
    public static final String PSYCHIATRIST_PROFILE_WRITE_OWN = "psychiatrist:profile:write:own";
    public static final String PSYCHIATRIST_DIRECTORY_READ = "psychiatrist:directory:read";
    public static final String AVAILABILITY_WRITE_OWN = "availability:write:own";

    // Appointments
    public static final String APPOINTMENT_WRITE_OWN = "appointment:write:own";
    public static final String APPOINTMENT_MANAGE_OWN = "appointment:manage:own";
    public static final String APPOINTMENT_READ_OWN = "appointment:read:own";

    // Clinical notes. There is deliberately no admin-level equivalent.
    public static final String CLINICALNOTE_WRITE_OWN = "clinicalnote:write:own";
    public static final String CLINICALNOTE_READ_OWN = "clinicalnote:read:own";
    public static final String CLINICALNOTE_READ_SHARED = "clinicalnote:read:shared";

    // Mood tracking
    public static final String MOOD_WRITE_OWN = "mood:write:own";
    public static final String MOOD_READ_OWN = "mood:read:own";
    public static final String MOOD_READ_GRANTED = "mood:read:granted";
    public static final String MOOD_SHARE_OWN = "mood:share:own";

    // Exercises
    public static final String EXERCISE_READ = "exercise:read";
    public static final String EXERCISE_COMPLETE = "exercise:complete";
    public static final String EXERCISE_AUTHOR = "exercise:author";

    // Content library
    public static final String CONTENT_READ_PUBLISHED = "content:read:published";
    public static final String CONTENT_UPLOAD_USER = "content:upload:user";
    public static final String CONTENT_PUBLISH_OFFICIAL = "content:publish:official";

    /**
     * Approve or reject somebody else's upload before it reaches the library.
     *
     * <p>Deliberately separate from {@link #CONTENT_PUBLISH_OFFICIAL}. The
     * review queue used to be gated on that one, which conflated two
     * unrelated abilities: "I may publish platform content without review"
     * and "I may sit in judgement on a user's upload". The first belongs to
     * whoever runs the platform's own library; the second is a moderation
     * job.
     *
     * <p>Conflating them had a visible consequence: the moderator role was
     * documented as doing content review and could not, because it had no
     * reason to hold a publish-official permission. The staff nav offered the
     * screen and the route bounced them to the dashboard.
     */
    public static final String CONTENT_REVIEW_USER_UPLOADS = "content:review:user-uploads";
    public static final String PLAYLIST_WRITE_OWN = "playlist:write:own";

    // Chatbot
    public static final String CHATBOT_MESSAGE = "chatbot:message";

    // Own account
    public static final String PROFILE_WRITE_OWN = "profile:write:own";
    public static final String SETTINGS_WRITE_OWN = "settings:write:own";
    public static final String DATA_EXPORT_OWN = "data:export:own";
    public static final String ACCOUNT_DELETE_OWN = "account:delete:own";
    public static final String BILLING_SELF_MANAGE = "billing:self:manage";

    // Administration
    public static final String USER_ROLE_ASSIGN = "user:role:assign";
    public static final String USER_SUSPEND = "user:suspend";
    public static final String AUDIT_LOG_READ = "audit:log:read";
    public static final String ANALYTICS_ADMIN_READ = "analytics:admin:read";
    public static final String PLATFORM_CONFIG_WRITE = "platform:config:write";
}
