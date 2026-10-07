-- Adds the WARM_SAND theme.
--
-- WHY THIS IS A THIRD MIGRATION TOUCHING ONE CONSTRAINT
-- V2 created the theme constraint, V22 replaced WARM_SAND with HIGH_CONTRAST,
-- and this one puts WARM_SAND back alongside it. That looks like churn, so it
-- is worth being clear about why none of it could be an edit to V2.
--
-- Flyway records a checksum for every applied migration and refuses to start
-- if one changes. V2 has already run in every environment that exists, so
-- editing it would stop those environments booting. Reference data is
-- corrected forward, always, even when the forward correction is a third bite
-- at the same constraint. Three honest migrations beat one edited one.
--
-- WHAT V22 GOT WRONG
-- V22 treated a disagreement between the code and the CSS as a naming
-- problem and picked a winner. It was not a naming problem: WARM_SAND was a
-- theme somebody asked for that never got a palette. Deleting the name made
-- the lists agree while quietly dropping the feature - which is the tidier
-- kind of mistake and the harder one to notice, because every check went
-- green.
--
-- WARM_SAND now has a real [data-theme='warm-sand'] block in themes.css, and
-- scripts/check-colour-contrast.py verifies its palette meets WCAG AA like
-- every other theme.

ALTER TABLE user_settings DROP CONSTRAINT IF EXISTS user_settings_theme_valid;

ALTER TABLE user_settings
  ADD CONSTRAINT user_settings_theme_valid CHECK (
    theme IN ('LIGHT', 'DARK', 'TEAL_CALM', 'LAVENDER_DUSK', 'WARM_SAND', 'HIGH_CONTRAST')
  );

-- No UPDATE this time. V22 moved every WARM_SAND row to HIGH_CONTRAST, and
-- those users made no choice we can now infer - silently moving them a second
-- time would be guessing on their behalf. Anyone who wants sand can pick it.
