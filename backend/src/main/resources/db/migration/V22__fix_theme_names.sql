-- Replaces the WARM_SAND theme with HIGH_CONTRAST.
--
-- WHY THIS IS A NEW MIGRATION RATHER THAN AN EDIT TO V2
-- V2 has already run everywhere it is going to run. Flyway records a checksum
-- for every applied migration and refuses to start if one changes, so editing
-- V2 would stop every existing environment from booting. Reference data gets
-- corrected forward, never in place.
--
-- WHAT WAS WRONG
-- The Java enum, this constraint, the TypeScript union and the CSS disagreed
-- about the fifth theme. Java and SQL said WARM_SAND; the TypeScript and the
-- five [data-theme] blocks in themes.css said high-contrast.
--
-- The consequences ran both ways:
--   * HIGH_CONTRAST could not be stored, so the accessibility theme - the one
--     the landing page advertises for low vision - was unusable.
--   * WARM_SAND could be stored but had no CSS, and an unknown theme does not
--     fall back. Every colour custom property resolves to empty, so surfaces,
--     borders and accents vanish. On a light background that looks almost
--     like the light theme, which is why it survived review.
--
-- HIGH_CONTRAST wins because the CSS, the client and the product copy all
-- already had it, and because an accessibility theme is a requirement rather
-- than a nice-to-have.

ALTER TABLE user_settings DROP CONSTRAINT IF EXISTS user_settings_theme_valid;

-- Move anyone who is on the old value. In this codebase that is only ever
-- demo or test data, but a real deployment would have real rows and silently
-- leaving them on a theme with no CSS is the exact bug this migration fixes.
UPDATE user_settings
SET theme = 'HIGH_CONTRAST'
WHERE theme = 'WARM_SAND';

ALTER TABLE user_settings
  ADD CONSTRAINT user_settings_theme_valid CHECK (
    theme IN ('LIGHT', 'DARK', 'TEAL_CALM', 'LAVENDER_DUSK', 'HIGH_CONTRAST')
  );
