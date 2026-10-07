-- V11: Appointments.
--
-- This is the most safety-critical table in the booking flow, because of one
-- specific race condition:
--
--   Two patients load the same practitioner's Tuesday 10:00 slot.
--   Both click Book at the same moment.
--   Both requests check "is 10:00 free?" and both get "yes".
--   Both then insert. The practitioner is now double-booked.
--
-- Checking availability in Java before inserting does NOT fix this, because
-- another transaction can always slip in between the check and the insert.
-- Fixing it in application code means explicit locking, which is easy to get
-- subtly wrong and easy for a future developer to remove by accident.
--
-- So we let the database enforce it. The EXCLUDE constraint below tells
-- Postgres: for any given practitioner, no two live appointments may have
-- overlapping time ranges. The second INSERT fails with a constraint
-- violation, and the service layer turns that into a friendly
-- "sorry, that slot was just taken" response.
--
-- This is why V1 installs btree_gist: comparing a uuid for equality AND a
-- time range for overlap in the same constraint needs it.

CREATE TABLE appointments (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  psychiatrist_profile_id uuid NOT NULL REFERENCES psychiatrist_profiles(id) ON DELETE RESTRICT,
  patient_user_id         uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,

  -- timestamptz, so an appointment is a real instant in time. The patient in
  -- Mumbai and the practitioner in Berlin see the same moment rendered in
  -- their own timezone, and daylight saving cannot shift it.
  starts_at               timestamptz NOT NULL,
  ends_at                 timestamptz NOT NULL,

  status                  varchar(15) NOT NULL DEFAULT 'REQUESTED',

  -- An unguessable room name generated at booking time. It is only revealed to
  -- the two participants, and only close to the session start, so the URL
  -- cannot be shared or found early.
  video_room_name         varchar(80),

  price_cents             integer NOT NULL DEFAULT 0,
  currency                varchar(3) NOT NULL DEFAULT 'USD',

  patient_note            varchar(1000),
  cancelled_by_user_id    uuid REFERENCES users(id) ON DELETE SET NULL,
  cancellation_reason     text,

  created_at              timestamptz NOT NULL DEFAULT now(),
  updated_at              timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT appointments_status_valid CHECK (
    status IN ('REQUESTED', 'CONFIRMED', 'REJECTED', 'CANCELLED', 'COMPLETED', 'NO_SHOW')
  ),
  CONSTRAINT appointments_time_order CHECK (ends_at > starts_at),
  CONSTRAINT appointments_price_sane CHECK (price_cents >= 0)

  -- Note: "a practitioner may not book themselves as a patient" is NOT
  -- enforced here. A CHECK constraint cannot read another table, so that rule
  -- lives in AppointmentBookingService, which can also return a clear message
  -- explaining the refusal. Documented here so the absence looks deliberate
  -- rather than forgotten.
);

CREATE TRIGGER appointments_set_updated_at
  BEFORE UPDATE ON appointments
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- The double-booking guard described above.
--
-- Read it as: "exclude any new row where the practitioner is the SAME (=) and
-- the time range OVERLAPS (&&) an existing row".
--
-- The WHERE clause matters: cancelled, rejected and no-show appointments no
-- longer occupy the calendar, so that time becomes bookable again.
ALTER TABLE appointments
  ADD CONSTRAINT appointments_no_overlap_per_psychiatrist
  EXCLUDE USING gist (
    psychiatrist_profile_id WITH =,
    tstzrange(starts_at, ends_at) WITH &&
  )
  WHERE (status IN ('REQUESTED', 'CONFIRMED', 'COMPLETED'));

-- A patient should not be in two places at once either.
ALTER TABLE appointments
  ADD CONSTRAINT appointments_no_overlap_per_patient
  EXCLUDE USING gist (
    patient_user_id WITH =,
    tstzrange(starts_at, ends_at) WITH &&
  )
  WHERE (status IN ('REQUESTED', 'CONFIRMED', 'COMPLETED'));

-- "Show me this practitioner's calendar for next week."
CREATE INDEX idx_appointments_psychiatrist_time ON appointments (psychiatrist_profile_id, starts_at);
-- "Show me my upcoming appointments."
CREATE INDEX idx_appointments_patient_time      ON appointments (patient_user_id, starts_at DESC);
-- The reminder job looks for confirmed sessions starting soon.
CREATE INDEX idx_appointments_upcoming
  ON appointments (starts_at)
  WHERE status = 'CONFIRMED';
