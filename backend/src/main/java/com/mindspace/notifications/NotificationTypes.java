package com.mindspace.notifications;

/** Notification type codes, as constants to prevent typos. */
public final class NotificationTypes {

    private NotificationTypes() {
    }

    public static final String APPOINTMENT_REQUESTED = "APPOINTMENT_REQUESTED";
    public static final String APPOINTMENT_CONFIRMED = "APPOINTMENT_CONFIRMED";
    public static final String APPOINTMENT_REJECTED = "APPOINTMENT_REJECTED";
    public static final String APPOINTMENT_CANCELLED = "APPOINTMENT_CANCELLED";
    public static final String APPOINTMENT_REMINDER = "APPOINTMENT_REMINDER";

    public static final String PSYCHIATRIST_APPROVED = "PSYCHIATRIST_APPROVED";
    public static final String PSYCHIATRIST_REJECTED = "PSYCHIATRIST_REJECTED";

    public static final String CONTENT_PUBLISHED = "CONTENT_PUBLISHED";

    /** A moderator formally warned the user about something they posted. */
    public static final String MODERATION_WARNING = "MODERATION_WARNING";

    /** Their post or comment was removed. */
    public static final String MODERATION_CONTENT_REMOVED = "MODERATION_CONTENT_REMOVED";

    public static final String SUBSCRIPTION_STARTED = "SUBSCRIPTION_STARTED";
    public static final String SUBSCRIPTION_PAYMENT_FAILED = "SUBSCRIPTION_PAYMENT_FAILED";
    public static final String SUBSCRIPTION_ENDED = "SUBSCRIPTION_ENDED";
}
