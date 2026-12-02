package com.mindspace.common.audit;

/** The action names written to the audit log, as constants to prevent typos. */
public final class AuditActions {

    private AuditActions() {
    }

    public static final String USER_SIGNED_UP = "USER_SIGNED_UP";
    public static final String USER_EMAIL_VERIFIED = "USER_EMAIL_VERIFIED";
    public static final String USER_PASSWORD_RESET = "USER_PASSWORD_RESET";
    public static final String USER_LOCKED_OUT = "USER_LOCKED_OUT";
    public static final String USER_SUSPENDED = "USER_SUSPENDED";
    public static final String USER_REINSTATED = "USER_REINSTATED";
    public static final String USER_DELETED = "USER_DELETED";
    public static final String ROLE_ASSIGNED = "ROLE_ASSIGNED";
    public static final String ROLE_REVOKED = "ROLE_REVOKED";
    public static final String REFRESH_TOKEN_REUSE_DETECTED = "REFRESH_TOKEN_REUSE_DETECTED";
    // --- Mood ---
    //
    // These record that a check-in happened, never the score or the note.
    // The audit log is read by support and engineering staff, so copying
    // private health data into it would create a second, less protected copy
    // of exactly the data the rest of this module works to keep private.
    public static final String MOOD_ENTRY_CREATED = "MOOD_ENTRY_CREATED";
    public static final String MOOD_ENTRY_UPDATED = "MOOD_ENTRY_UPDATED";
    public static final String MOOD_SHARE_GRANTED = "MOOD_SHARE_GRANTED";
    public static final String MOOD_SHARE_REVOKED = "MOOD_SHARE_REVOKED";

    /**
     * A practitioner opened a patient's shared history.
     *
     * <p>Recorded so that a patient who asks "has my doctor looked at this?"
     * can be given a truthful answer with dates.
     */
    public static final String MOOD_SHARED_HISTORY_VIEWED = "MOOD_SHARED_HISTORY_VIEWED";

    // --- Practitioner verification ---
    public static final String PSYCHIATRIST_APPLICATION_SUBMITTED = "PSYCHIATRIST_APPLICATION_SUBMITTED";

    /**
     * An administrator opened an application, which reveals the decrypted
     * licence number. The most privileged read in the admin interface, so it is
     * audited every single time.
     */
    public static final String PSYCHIATRIST_APPLICATION_VIEWED = "PSYCHIATRIST_APPLICATION_VIEWED";

    public static final String PSYCHIATRIST_APPROVED = "PSYCHIATRIST_APPROVED";
    public static final String PSYCHIATRIST_REJECTED = "PSYCHIATRIST_REJECTED";
    // --- Appointments and clinical notes ---
    public static final String APPOINTMENT_BOOKED = "APPOINTMENT_BOOKED";
    public static final String APPOINTMENT_CONFIRMED = "APPOINTMENT_CONFIRMED";
    public static final String APPOINTMENT_REJECTED = "APPOINTMENT_REJECTED";
    public static final String APPOINTMENT_CANCELLED = "APPOINTMENT_CANCELLED";

    /**
     * A clinical note was written or edited.
     *
     * <p>Records that it happened and whether it was shared, never the text.
     * Reads are recorded separately in appointment_note_access_log, which is
     * the table you hand to a patient asking who saw their notes.
     */
    public static final String CLINICAL_NOTE_SAVED = "CLINICAL_NOTE_SAVED";

    // --- Chatbot and safety ---

    /**
     * A user cleared their chatbot thread.
     *
     * <p>Audited because "clear chat" hides rather than deletes, and a user who
     * later asks what happened to their messages deserves a truthful timeline.
     */
    public static final String CHAT_THREAD_CLEARED = "CHAT_THREAD_CLEARED";

    /**
     * The automated crisis check raised a safety event.
     *
     * <p>Records the source and severity, never the text. The safety event row
     * itself is the operational record; this is the immutable trace that it was
     * created, so an event that is later dismissed cannot be made to look as
     * though it never happened.
     */
    public static final String SAFETY_EVENT_RAISED = "SAFETY_EVENT_RAISED";

    /** A moderator reviewed a safety event and recorded what they did. */
    public static final String SAFETY_EVENT_REVIEWED = "SAFETY_EVENT_REVIEWED";

    public static final String POST_REMOVED = "POST_REMOVED";
    public static final String POST_RESTORED = "POST_RESTORED";
    public static final String CONTENT_PUBLISHED = "CONTENT_PUBLISHED";
    public static final String CONTENT_REJECTED = "CONTENT_REJECTED";
}
