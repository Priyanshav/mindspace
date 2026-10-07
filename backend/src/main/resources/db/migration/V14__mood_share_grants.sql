-- V14: Letting a patient share their mood history with their psychiatrist.
--
-- This is opt-in, per practitioner, and revocable. The absence of a row means
-- "not shared", and the service returns 403 rather than an empty list, because
-- an empty list would wrongly suggest the patient has not been logging.
--
-- We keep revoked grants instead of deleting them so that "I shared this in
-- March and withdrew it in June" remains answerable.
CREATE TABLE mood_share_grants (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  patient_user_id         uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  psychiatrist_profile_id uuid NOT NULL REFERENCES psychiatrist_profiles(id) ON DELETE CASCADE,

  granted_at              timestamptz NOT NULL DEFAULT now(),
  revoked_at              timestamptz
);

-- Only ONE active grant may exist per patient/practitioner pair. Revoked rows
-- are excluded from the constraint, so a patient can grant, revoke, and grant
-- again without hitting a duplicate-key error.
CREATE UNIQUE INDEX idx_mood_share_grants_active_unique
  ON mood_share_grants (patient_user_id, psychiatrist_profile_id)
  WHERE revoked_at IS NULL;

CREATE INDEX idx_mood_share_grants_psychiatrist
  ON mood_share_grants (psychiatrist_profile_id)
  WHERE revoked_at IS NULL;
