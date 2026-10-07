package com.mindspace.moderation;

import com.mindspace.common.error.ForbiddenException;

import java.util.Locale;
import java.util.Set;

/**
 * The only kinds of thing a moderator may act on.
 *
 * <h2>Read this class. It is the wall between moderation and clinical data.</h2>
 *
 * <p>Moderators exist to keep the community safe: they remove abusive posts,
 * hide graphic images, and warn people who are harassing others. Nothing about
 * that job requires reading a clinical note, a mood entry, or a chatbot
 * transcript, and a moderator is a role that gets handed out relatively freely
 * as a platform grows.
 *
 * <p>Both the flag and the action tables store a {@code target_type} as free
 * text. Without a check, {@code POST /api/moderation/actions} with
 * {@code targetType: "APPOINTMENT_NOTE"} would be a perfectly well-formed
 * request. It would not read the note - the moderation service has no code to
 * do that - but it would write a row claiming a clinical record had been
 * moderated, and any future feature that switches on target type would inherit
 * a type nobody designed for.
 *
 * <p>So the accepted list is a whitelist, held in one place, and anything else
 * is refused. Adding a new moderatable type is a deliberate edit to this file,
 * which is exactly the sort of change that should require a second pair of eyes.
 */
public final class ModerationTargets {

    private ModerationTargets() {
    }

    public static final String POST = "POST";
    public static final String COMMENT = "COMMENT";
    public static final String CONTENT_ITEM = "CONTENT_ITEM";
    public static final String USER = "USER";

    /**
     * Everything a moderator may touch.
     *
     * <p>Note what is absent and must stay absent: APPOINTMENT_NOTE,
     * MOOD_ENTRY, CHAT_MESSAGE, PSYCHIATRIST_DOCUMENT.
     */
    private static final Set<String> ALLOWED = Set.of(POST, COMMENT, CONTENT_ITEM, USER);

    /**
     * Checks a target type and returns it normalised.
     *
     * <p>Throws rather than returning a boolean, so a caller cannot forget to
     * look at the answer - the same reasoning as
     * {@link com.mindspace.security.OwnershipGuard}.
     *
     * @param targetType whatever the client sent
     * @return the upper-case form, safe to store
     */
    public static String requireModeratable(String targetType) {

        if (targetType == null) {
            throw new ForbiddenException("Moderation needs to know what kind of thing this is.");
        }

        String normalised = targetType.trim().toUpperCase(Locale.ROOT);

        if (!ALLOWED.contains(normalised)) {
            // The message names the allowed values, because a moderator who
            // gets this error has hit a client bug and needs to be able to say
            // something useful in the bug report. It gives nothing away: the
            // list is in the public API documentation.
            throw new ForbiddenException(
                    "Moderation only applies to posts, comments, library content and accounts. "
                            + "\"" + normalised + "\" is not something moderators can act on.");
        }

        return normalised;
    }
}
