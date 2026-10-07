/**
 * The permission strings, as constants.
 *
 * These mirror com.mindspace.security.Permissions on the backend. Written out
 * so that `can(PERMISSIONS.MODERATION_QUEUE_READ)` is checked by the compiler,
 * where `can('moderation:queue:read')` is a string literal that fails silently
 * if it is misspelled - and a permission check that silently returns false
 * just makes a menu item disappear, which nobody reports as a bug.
 *
 * The names are grouped the same way as the backend file, so the two can be
 * compared side by side.
 *
 * Reminder, because it matters: these decide what to render. The server checks
 * the same permissions again and is what actually enforces them.
 */

export const PERMISSIONS = {
  /* ---- Mood ---- */
  MOOD_READ_OWN: 'mood:read:own',
  MOOD_WRITE_OWN: 'mood:write:own',
  MOOD_SHARE_OWN: 'mood:share:own',
  /** A practitioner reading a patient's mood, only where it has been shared. */
  MOOD_READ_GRANTED: 'mood:read:granted',

  /* ---- Social ---- */
  POST_CREATE: 'post:create',
  POST_UPDATE_OWN: 'post:update:own',
  POST_DELETE_OWN: 'post:delete:own',
  COMMENT_CREATE: 'comment:create',
  COMMENT_DELETE_OWN: 'comment:delete:own',
  LIKE_TOGGLE: 'like:toggle',
  SAVE_TOGGLE: 'save:toggle',
  FOLLOW_TOGGLE: 'follow:toggle',
  FEED_READ_PUBLIC: 'feed:read:public',
  REPORT_CREATE: 'report:create',

  /* ---- Exercises and content ---- */
  EXERCISE_READ: 'exercise:read',
  EXERCISE_COMPLETE: 'exercise:complete',
  EXERCISE_AUTHOR: 'exercise:author',
  CONTENT_READ_PUBLISHED: 'content:read:published',
  CONTENT_UPLOAD_USER: 'content:upload:user',
  CONTENT_PUBLISH_OFFICIAL: 'content:publish:official',
  CONTENT_REVIEW_USER_UPLOADS: 'content:review:user-uploads',
  PLAYLIST_WRITE_OWN: 'playlist:write:own',

  /* ---- Appointments ---- */
  APPOINTMENT_READ_OWN: 'appointment:read:own',
  APPOINTMENT_WRITE_OWN: 'appointment:write:own',
  /** The practitioner's side: confirming, rejecting, recording outcomes. */
  APPOINTMENT_MANAGE_OWN: 'appointment:manage:own',
  AVAILABILITY_WRITE_OWN: 'availability:write:own',

  /* ---- Clinical notes ----

     Read SECURITY.md before touching anything guarded by these. Clinical
     notes are the most sensitive data in the system: a SUPER_ADMIN cannot
     read them, there is no break-glass, and every read is written to an
     access log. */
  CLINICALNOTE_WRITE_OWN: 'clinicalnote:write:own',
  CLINICALNOTE_READ_OWN: 'clinicalnote:read:own',
  /** The patient reading a note their practitioner chose to share. */
  CLINICALNOTE_READ_SHARED: 'clinicalnote:read:shared',

  /* ---- Practitioners ---- */
  PSYCHIATRIST_DIRECTORY_READ: 'psychiatrist:directory:read',
  PSYCHIATRIST_APPLICATION_SUBMIT: 'psychiatrist:application:submit',
  PSYCHIATRIST_PROFILE_WRITE_OWN: 'psychiatrist:profile:write:own',
  PSYCHIATRIST_VERIFICATION_DECIDE: 'psychiatrist:verification:decide',

  /* ---- Assistant ---- */
  CHATBOT_MESSAGE: 'chatbot:message',

  /* ---- Moderation and safety ---- */
  MODERATION_QUEUE_READ: 'moderation:queue:read',
  MODERATION_ACTION_APPLY: 'moderation:action:apply',
  SAFETY_EVENTS_READ: 'safety:events:read',
  /** Suspending an account. Administrators only, never moderators. */
  USER_SUSPEND: 'user:suspend',
  USER_ROLE_ASSIGN: 'user:role:assign',

  /* ---- Account ---- */
  PROFILE_WRITE_OWN: 'profile:write:own',
  SETTINGS_WRITE_OWN: 'settings:write:own',
  BILLING_SELF_MANAGE: 'billing:self:manage',
  DATA_EXPORT_OWN: 'data:export:own',
  ACCOUNT_DELETE_OWN: 'account:delete:own',

  /* ---- Platform ---- */
  AUDIT_LOG_READ: 'audit:log:read',
  ANALYTICS_ADMIN_READ: 'analytics:admin:read',
  PLATFORM_CONFIG_WRITE: 'platform:config:write',
} as const;

export type Permission = (typeof PERMISSIONS)[keyof typeof PERMISSIONS];
