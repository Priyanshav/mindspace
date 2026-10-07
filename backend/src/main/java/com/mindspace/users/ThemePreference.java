package com.mindspace.users;

/**
 * The six themes a user can choose.
 *
 * <p>Stored server-side so a user's choice follows them to a new device,
 * rather than living in one browser's local storage.
 *
 * <p>THESE NAMES ARE A CONTRACT WITH THE CSS
 *
 * <p>Each value corresponds to a {@code [data-theme="..."]} block in
 * {@code frontend/src/styles/themes.css}, lower-cased with underscores turned
 * into hyphens: {@code HIGH_CONTRAST} becomes {@code high-contrast}. Every
 * colour in the app is a custom property defined inside those blocks.
 *
 * <p>So a value here with no matching CSS block does not fall back to
 * anything - it produces a page where every colour variable resolves to
 * nothing. Text goes browser-default black, surfaces and borders disappear,
 * and on a white background the result looks close enough to the light theme
 * that it can be mistaken for working.
 *
 * <p>That happened during this build. This enum listed {@code WARM_SAND}, a
 * theme the CSS never had, while the CSS and the frontend both had
 * {@code high-contrast}, which this enum would have rejected. The
 * high-contrast theme - the one that exists for low vision, and the one the
 * landing page advertises - could not be saved at all, and anyone whose
 * stored theme was WARM_SAND browsed with no palette.
 *
 * <p>Both now exist properly: WARM_SAND was given the real palette it never
 * had, rather than being deleted to make the lists agree.
 *
 * <p>{@code scripts/check-contract-drift.py} now compares this enum against
 * the SQL constraint, the TypeScript union and the CSS blocks, so the four
 * cannot separate again.
 */
public enum ThemePreference {
    LIGHT,
    DARK,
    TEAL_CALM,
    LAVENDER_DUSK,

    /** Sand and clay. The warmest of the six. */
    WARM_SAND,

    /**
     * The accessibility theme. Maximum contrast, and it also disables
     * animation - see the reduced-motion block in themes.css.
     *
     * <p>Deliberately excluded from the pass that warmed and de-saturated
     * every other theme. Softening this one to make it prettier would help
     * nobody who uses it and harm everybody who needs it.
     */
    HIGH_CONTRAST
}
