package com.mindspace.moderation;

import com.mindspace.common.error.ForbiddenException;

import java.util.Locale;
import java.util.Set;

/** The five things a moderator can decide, matching the schema's CHECK constraint. */
public final class ModerationActions {

    private ModerationActions() {
    }

    /** Hide the content. Does not delete it. */
    public static final String REMOVE = "REMOVE";

    /** Put it back, after a removal or an automatic hold. */
    public static final String RESTORE = "RESTORE";

    /** Tell the user their content broke a rule, and leave it up. */
    public static final String WARN = "WARN";

    /** Stop the account signing in. Needs a higher permission than the rest. */
    public static final String SUSPEND = "SUSPEND";

    /** There was nothing wrong. Closes the flag. */
    public static final String DISMISS = "DISMISS";

    private static final Set<String> ALL = Set.of(REMOVE, RESTORE, WARN, SUSPEND, DISMISS);

    public static String requireKnown(String action) {

        String normalised = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);

        if (!ALL.contains(normalised)) {
            throw new ForbiddenException(
                    "\"" + action + "\" is not a moderation action. "
                            + "Use REMOVE, RESTORE, WARN, SUSPEND or DISMISS.");
        }

        return normalised;
    }
}
