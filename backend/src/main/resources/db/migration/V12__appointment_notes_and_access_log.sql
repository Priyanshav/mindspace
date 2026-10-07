-- V12: Post-session clinical notes, and a record of who read them.
--
-- This is the most sensitive table in the product. Three rules shape it:
--
-- 1. The body is encrypted by the application (AES-GCM) before insert. A
--    database backup or a leaked dump does not reveal note contents.
-- 2. Notes are never returned by a list endpoint. There is no
--    "GET /notes" that walks the table. You fetch one note by id, and the
--    service checks you are either its author or the patient it was shared
--    with. This makes accidental bulk exposure much harder to write.
-- 3. Every read is logged. See appointment_note_access_log below.
--
-- Also worth stating plainly: there is no permission anywhere in this system
-- that lets a SUPER_ADMIN read these. That was a deliberate product decision,
-- not an oversight.
CREATE TABLE appointment_notes (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  appointment_id       uuid NOT NULL REFERENCES appointments(id) ON DELETE CASCADE,
  -- Always the practitioner. Kept explicit rather than derived so the note
  -- still shows its author if the appointment record changes.
  author_user_id       uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,

  body_encrypted       text NOT NULL,

  -- Defaults to false. A note is private to the practitioner unless they
  -- actively choose to share it with the patient. Defaulting this to true
  -- would change the meaning of every note ever written.
  shared_with_patient  boolean NOT NULL DEFAULT false,
  shared_at            timestamptz,

  created_at           timestamptz NOT NULL DEFAULT now(),
  updated_at           timestamptz NOT NULL DEFAULT now(),

  -- One note per appointment keeps "which note is current?" from ever being a
  -- question. Editing updates this row.
  CONSTRAINT appointment_notes_one_per_appointment UNIQUE (appointment_id)
);

CREATE TRIGGER appointment_notes_set_updated_at
  BEFORE UPDATE ON appointment_notes
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();


-- Who opened a clinical note, and when.
--
-- Written on every successful read, including reads by the note's own author.
-- If a practitioner's account is ever compromised, this is how you find out
-- exactly which patients' notes were opened.
CREATE TABLE appointment_note_access_log (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  appointment_note_id  uuid NOT NULL REFERENCES appointment_notes(id) ON DELETE CASCADE,
  -- Deliberately NOT a foreign key. See the note below.
  viewer_user_id       uuid NOT NULL,
  viewed_at            timestamptz NOT NULL DEFAULT now(),
  -- Stored as text, not the Postgres inet type. inet would give free
  -- validation, but mapping it in JPA needs a custom Hibernate type, and a
  -- custom type is exactly the kind of hidden machinery that makes a
  -- codebase hard to read. varchar(45) fits any IPv4 or IPv6 address.
  ip_address           varchar(45)
);

CREATE INDEX idx_note_access_log_note   ON appointment_note_access_log (appointment_note_id, viewed_at DESC);
CREATE INDEX idx_note_access_log_viewer ON appointment_note_access_log (viewer_user_id, viewed_at DESC);

-- Why viewer_user_id has no foreign key.
--
-- It used to be:
--
--   viewer_user_id uuid NOT NULL REFERENCES users(id) ON DELETE SET NULL
--
-- which looks careful and is broken. NOT NULL and ON DELETE SET NULL are a
-- contradiction: when the referenced user is deleted, Postgres tries to set
-- this column to NULL, the NOT NULL constraint refuses, and the DELETE fails
-- with "null value in column viewer_user_id violates not-null constraint".
--
-- The practical effect: as soon as a practitioner had read one clinical note,
-- their account could never be deleted. "Delete my account" would return a 500
-- for exactly the people with the most data on the platform, and honouring an
-- erasure request would need a DBA. Nothing in the application would have
-- reported this; it only appears the first time somebody tries to leave.
--
-- Dropping the constraint is the right fix rather than making the column
-- nullable, for the same reason audit_logs has no foreign keys: this is a
-- historical record, and "who viewed it" must stay readable after the viewer's
-- account is gone. The application shows a name it looks up separately, and
-- falls back to "deleted user" when there is nothing to find.

