-- V10: When a psychiatrist is available.
--
-- The important design decision: we store RULES, not slots.
--
-- The obvious alternative is a "slots" table with one row per bookable
-- 50-minute window. That is easy to query but terrible in practice: a single
-- practitioner working 8 hours a day generates ~2,500 rows a year, almost all
-- of them empty, and changing working hours means regenerating thousands of
-- rows. It also raises the question of how far into the future to generate.
--
-- Instead we store the weekly pattern here, store the exceptions separately,
-- and compute the bookable slots on demand for whatever date range the patient
-- is actually looking at. Booked appointments are then subtracted from that
-- computed list.

CREATE TABLE availability_rules (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  psychiatrist_profile_id uuid NOT NULL REFERENCES psychiatrist_profiles(id) ON DELETE CASCADE,

  -- 0 = Monday through 6 = Sunday. We use Monday-first to match the
  -- Monday-to-Sunday week used by the mood graph, so the whole product has one
  -- idea of where a week starts.
  day_of_week             smallint NOT NULL,

  -- Local wall-clock time in the practitioner's timezone, e.g. 09:00 to 17:00.
  start_time              time NOT NULL,
  end_time                time NOT NULL,
  slot_minutes            smallint NOT NULL DEFAULT 50,

  -- Copied from the profile when the rule is created. Kept here so that if the
  -- practitioner later moves country, previously-created rules still mean what
  -- they meant when they were written.
  timezone                varchar(64) NOT NULL,

  -- Lets someone change their hours from a future date without destroying the
  -- history of what their hours used to be.
  effective_from          date NOT NULL DEFAULT CURRENT_DATE,
  effective_to            date,

  created_at              timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT availability_rules_day_valid   CHECK (day_of_week BETWEEN 0 AND 6),
  CONSTRAINT availability_rules_time_order  CHECK (end_time > start_time),
  CONSTRAINT availability_rules_slot_sane   CHECK (slot_minutes BETWEEN 10 AND 480),
  CONSTRAINT availability_rules_date_order  CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE INDEX idx_availability_rules_profile
  ON availability_rules (psychiatrist_profile_id, day_of_week);


-- One-off overrides: holidays, sick days, or extra hours on a particular date.
--
-- is_available = false carves a hole out of the weekly pattern.
-- is_available = true adds a window that the weekly pattern does not include.
-- Exceptions always win over rules.
CREATE TABLE availability_exceptions (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  psychiatrist_profile_id uuid NOT NULL REFERENCES psychiatrist_profiles(id) ON DELETE CASCADE,

  exception_date          date NOT NULL,
  -- Null start and end means the whole day.
  start_time              time,
  end_time                time,
  is_available            boolean NOT NULL,
  note                    varchar(200),

  created_at              timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT availability_exceptions_time_order CHECK (
    start_time IS NULL OR end_time IS NULL OR end_time > start_time
  ),
  -- Either both times are set, or neither is.
  CONSTRAINT availability_exceptions_times_paired CHECK (
    (start_time IS NULL) = (end_time IS NULL)
  )
);

CREATE INDEX idx_availability_exceptions_profile_date
  ON availability_exceptions (psychiatrist_profile_id, exception_date);
