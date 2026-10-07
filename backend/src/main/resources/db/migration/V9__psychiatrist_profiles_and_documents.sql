-- V9: Psychiatrist accounts.
--
-- A psychiatrist is a normal row in "users" plus one row here. We did not add
-- these columns to the users table because 99% of users are patients and would
-- have carried a dozen permanently-null clinical columns. It also keeps a
-- clean rule: if you have a psychiatrist_profiles row you are a practitioner,
-- and the row's verification_status decides what you are allowed to do.
CREATE TABLE psychiatrist_profiles (
  id                       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  -- UNIQUE: one practitioner profile per user account.
  user_id                  uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,

  -- Encrypted with AES-GCM by the application before it ever reaches the
  -- database. It is a regulated personal identifier, so it gets the same
  -- treatment as clinical notes. Stored as base64 text, which is why the type
  -- is text and not varchar(20).
  license_number_encrypted text NOT NULL,
  license_issuing_body     varchar(120) NOT NULL,

  -- Postgres arrays rather than join tables. This is a deliberate shortcut:
  -- specialties and languages are only ever read as a whole list and filtered
  -- with "contains", never joined or renamed centrally. A GIN index (added in
  -- V20) makes the filter fast.
  specialties              text[] NOT NULL DEFAULT '{}',
  languages                text[] NOT NULL DEFAULT '{}',

  bio                      varchar(2000),
  years_experience         smallint,

  -- Money is stored as integer cents, never as a float. 0.1 + 0.2 does not
  -- equal 0.3 in floating point, and that is not acceptable for prices.
  session_rate_cents       integer NOT NULL DEFAULT 0,
  currency                 varchar(3) NOT NULL DEFAULT 'USD',
  session_minutes          smallint NOT NULL DEFAULT 50,

  -- The practitioner's own timezone. Their availability is entered in local
  -- wall-clock time, so we need this to turn "Tuesdays 09:00-17:00" into real
  -- instants for a patient in another country.
  timezone                 varchar(64) NOT NULL DEFAULT 'UTC',

  verification_status      varchar(15) NOT NULL DEFAULT 'PENDING',
  verified_at              timestamptz,
  verified_by_user_id      uuid REFERENCES users(id) ON DELETE SET NULL,
  -- Shown to the applicant when rejected, so the decision is not a black box.
  rejection_reason         text,

  accepting_new_patients   boolean NOT NULL DEFAULT true,

  created_at               timestamptz NOT NULL DEFAULT now(),
  updated_at               timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT psychiatrist_profiles_user_unique UNIQUE (user_id),
  CONSTRAINT psychiatrist_profiles_status_valid CHECK (
    verification_status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')
  ),
  CONSTRAINT psychiatrist_profiles_rate_sane CHECK (session_rate_cents >= 0),
  CONSTRAINT psychiatrist_profiles_session_length_sane CHECK (
    session_minutes > 0 AND session_minutes <= 480
  ),
  -- A rejection must say why. Enforced here so no code path can produce a
  -- silent rejection.
  CONSTRAINT psychiatrist_profiles_rejection_has_reason CHECK (
    verification_status <> 'REJECTED' OR rejection_reason IS NOT NULL
  )
);

CREATE TRIGGER psychiatrist_profiles_set_updated_at
  BEFORE UPDATE ON psychiatrist_profiles
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- The admin verification queue reads this.
CREATE INDEX idx_psychiatrist_profiles_status ON psychiatrist_profiles (verification_status, created_at);


-- Identity and licence documents supporting an application.
--
-- These are the most sensitive files on the platform. The media_assets row
-- holds them like any other upload, but access is restricted to SUPER_ADMIN
-- and the owning practitioner, and the signed URL they get has a much shorter
-- lifetime than ordinary media.
CREATE TABLE psychiatrist_documents (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  psychiatrist_profile_id uuid NOT NULL REFERENCES psychiatrist_profiles(id) ON DELETE CASCADE,
  media_asset_id          uuid NOT NULL REFERENCES media_assets(id) ON DELETE RESTRICT,

  document_type           varchar(20) NOT NULL,   -- GOV_ID | LICENSE | CERTIFICATE
  review_status           varchar(15) NOT NULL DEFAULT 'PENDING',
  reviewer_note           text,
  uploaded_at             timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT psychiatrist_documents_type_valid CHECK (
    document_type IN ('GOV_ID', 'LICENSE', 'CERTIFICATE')
  ),
  CONSTRAINT psychiatrist_documents_review_valid CHECK (
    review_status IN ('PENDING', 'ACCEPTED', 'REJECTED')
  )
);

CREATE INDEX idx_psychiatrist_documents_profile ON psychiatrist_documents (psychiatrist_profile_id);
