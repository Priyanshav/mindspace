package com.mindspace.mood.dto;

/**
 * Whether the user has checked in today, and the entry if they have.
 *
 * <p>Two fields rather than a bare nullable entry, because "no check-in yet"
 * is a normal state that the home screen asks about on every single load, not
 * an error. Returning 200 with {@code logged: false} keeps it out of the
 * browser console and the server logs. A 404 would be a lie: the endpoint
 * exists and answered correctly.
 *
 * @param logged true when there is an entry for the user's own local today.
 *               A {@code boolean} rather than {@code Boolean} so the client
 *               never has to consider a third, null state.
 * @param entry  today's check-in, or null when {@code logged} is false. The
 *               two fields always agree; {@code logged} exists so that a
 *               client reads a flag rather than testing an object for null.
 */
public record TodaysMoodResponse(boolean logged, MoodEntryResponse entry) {

    /** The "you have not checked in yet" case, written once so call sites do not repeat it. */
    public static TodaysMoodResponse notLoggedYet() {
        return new TodaysMoodResponse(false, null);
    }

    /** The "here is today's check-in" case. */
    public static TodaysMoodResponse of(MoodEntryResponse entry) {
        return new TodaysMoodResponse(true, entry);
    }
}
