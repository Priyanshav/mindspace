-- V13: The daily mood check-in.
--
-- The whole once-per-day rule rests on two choices in this table.
--
-- CHOICE 1: entry_date is a DATE, not a timestamp.
--
--   "Once per day" only means something in the user's own timezone. Midnight
--   in Kolkata is not midnight in Berlin. So the application reads
--   users.timezone, works out that user's current local calendar date, and
--   uses it as the key. Someone logging at 00:30 local time gets today, which
--   is what they expect.
--
-- CHOICE 2: a UNIQUE constraint on (user_id, entry_date).
--
--   The UI hides the form once you have logged today, but a UI check is not a
--   rule. Someone with two tabs open, a double-tap, or curl could send two
--   requests. The database refuses the second one. That turns "we hope this
--   only happens once a day" into "this can only happen once a day".
--
-- The mood note is private by default and never appears in the social feed.
CREATE TABLE mood_entries (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,

  entry_date date NOT NULL,

  -- 1 = Very Sad, 2 = Sad, 3 = Neutral, 4 = Good, 5 = Great.
  -- One scale, whole numbers, used identically everywhere in the product.
  mood_score smallint NOT NULL,

  -- "What happened today that made you feel this way?" Optional but
  -- encouraged, and length-capped so the weekly view stays readable.
  note       varchar(500),

  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT mood_entries_one_per_day UNIQUE (user_id, entry_date),
  CONSTRAINT mood_entries_score_range CHECK (mood_score BETWEEN 1 AND 5),
  -- Guards against a timezone bug writing entries into the future.
  CONSTRAINT mood_entries_not_future  CHECK (entry_date <= CURRENT_DATE + 1)
);

CREATE TRIGGER mood_entries_set_updated_at
  BEFORE UPDATE ON mood_entries
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Serves both "have I logged today?" and "give me this Monday-to-Sunday week",
-- which are the only two questions this table is ever asked.
CREATE INDEX idx_mood_entries_user_date ON mood_entries (user_id, entry_date DESC);
