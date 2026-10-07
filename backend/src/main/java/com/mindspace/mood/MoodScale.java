package com.mindspace.mood;

/**
 * The one place the 1-to-5 mood scale is defined.
 *
 * <p>The scale appears in the check-in buttons, the weekly graph, the practitioner's
 * view and the emails. If each of those decided for itself what a 3 was called,
 * they would drift apart, and a patient and their psychiatrist would end up
 * looking at the same number under two different names.
 *
 * <p>The numbers are stored, not the names. Storing "Neutral" would make
 * averages impossible and would break the moment the wording was reworded.
 */
public final class MoodScale {

    public static final int LOWEST = 1;
    public static final int HIGHEST = 5;

    private MoodScale() {
        // Utility class; never instantiated.
    }

    /**
     * The human name for a score.
     *
     * <p>Written as a switch over every valid value with an explicit default,
     * rather than an array lookup, so that an unexpected number returns
     * something harmless instead of throwing an index error inside a graph.
     */
    public static String labelFor(int moodScore) {
        return switch (moodScore) {
            case 1 -> "Very low";
            case 2 -> "Low";
            case 3 -> "Okay";
            case 4 -> "Good";
            case 5 -> "Great";
            default -> "Unknown";
        };
    }

    /**
     * The emoji shown on the check-in buttons.
     *
     * <p>Kept next to the labels so the two can never disagree about which
     * face means which number.
     */
    public static String emojiFor(int moodScore) {
        return switch (moodScore) {
            case 1 -> "\uD83D\uDE22"; // crying face
            case 2 -> "\uD83D\uDE41"; // slightly frowning face
            case 3 -> "\uD83D\uDE10"; // neutral face
            case 4 -> "\uD83D\uDE42"; // slightly smiling face
            case 5 -> "\uD83D\uDE04"; // grinning face with smiling eyes
            default -> "\u2753";      // question mark
        };
    }
}
