-- V15: The mental health exercise library, and private progress tracking.

CREATE TABLE exercises (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  title             varchar(200) NOT NULL,
  -- Used in the URL, e.g. /exercises/box-breathing.
  slug              varchar(200) NOT NULL,

  kind              varchar(25) NOT NULL,
  summary           varchar(400) NOT NULL,
  -- Markdown so an exercise can have headings, ordered steps and emphasis
  -- without us building a block editor.
  body_markdown     text NOT NULL,

  duration_minutes  smallint,
  difficulty        varchar(15) NOT NULL DEFAULT 'BEGINNER',

  -- OFFICIAL content is curated by the platform. PSYCHIATRIST content is
  -- written by a verified practitioner and must pass moderation first.
  source            varchar(15) NOT NULL DEFAULT 'OFFICIAL',
  created_by_user_id uuid REFERENCES users(id) ON DELETE SET NULL,

  moderation_status varchar(15) NOT NULL DEFAULT 'APPROVED',
  published_at      timestamptz,

  -- Optional audio for guided meditations.
  media_asset_id    uuid REFERENCES media_assets(id) ON DELETE SET NULL,

  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT exercises_slug_unique UNIQUE (slug),
  CONSTRAINT exercises_kind_valid CHECK (
    kind IN ('BREATHING', 'CBT_WORKSHEET', 'JOURNAL_PROMPT', 'GUIDED_MEDITATION', 'GROUNDING')
  ),
  CONSTRAINT exercises_source_valid     CHECK (source IN ('OFFICIAL', 'PSYCHIATRIST')),
  CONSTRAINT exercises_difficulty_valid CHECK (difficulty IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
  CONSTRAINT exercises_moderation_valid CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE TRIGGER exercises_set_updated_at
  BEFORE UPDATE ON exercises
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX idx_exercises_published
  ON exercises (kind, published_at DESC)
  WHERE moderation_status = 'APPROVED' AND published_at IS NOT NULL;


-- Free-text tags for filtering by mood or theme, e.g. 'anxiety', 'sleep'.
CREATE TABLE exercise_tags (
  exercise_id uuid NOT NULL REFERENCES exercises(id) ON DELETE CASCADE,
  tag         varchar(40) NOT NULL,
  PRIMARY KEY (exercise_id, tag)
);

CREATE INDEX idx_exercise_tags_tag ON exercise_tags (tag);


-- A record that a user finished an exercise.
--
-- Unlike mood entries there is no once-per-day limit here, because doing a
-- breathing exercise three times in a hard afternoon is a good thing, not
-- something to block. private_note is visible only to the user, always.
CREATE TABLE exercise_completions (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id          uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  exercise_id      uuid NOT NULL REFERENCES exercises(id) ON DELETE CASCADE,

  completed_at     timestamptz NOT NULL DEFAULT now(),
  duration_seconds integer,
  private_note     varchar(1000)
);

CREATE INDEX idx_exercise_completions_user ON exercise_completions (user_id, completed_at DESC);


-- Streaks.
--
-- These are derived data that we cache, because recalculating "how many days
-- in a row" from the full history on every dashboard load would get slower the
-- longer someone used the product - exactly backwards from what you want.
--
-- last_activity_date is what makes the update logic simple: if it is
-- yesterday, increment; if it is today, do nothing; anything older, reset to 1.
CREATE TABLE user_streaks (
  user_id            uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  streak_type        varchar(20) NOT NULL,   -- MOOD_LOG | EXERCISE
  current_count      integer NOT NULL DEFAULT 0,
  longest_count      integer NOT NULL DEFAULT 0,
  last_activity_date date,
  updated_at         timestamptz NOT NULL DEFAULT now(),

  PRIMARY KEY (user_id, streak_type),
  CONSTRAINT user_streaks_type_valid   CHECK (streak_type IN ('MOOD_LOG', 'EXERCISE')),
  CONSTRAINT user_streaks_counts_sane  CHECK (current_count >= 0 AND longest_count >= current_count)
);

CREATE TRIGGER user_streaks_set_updated_at
  BEFORE UPDATE ON user_streaks
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
