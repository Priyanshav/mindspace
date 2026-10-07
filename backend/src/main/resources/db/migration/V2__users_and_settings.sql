-- V2: The users table and the per-user settings table.
--
-- These are separated on purpose. "users" holds identity and login state that
-- the auth code reads on almost every request. "user_settings" holds
-- preferences that are read rarely (theme, notification choices). Splitting
-- them keeps the hot table narrow, and means adding a new preference does not
-- touch the table the login path depends on.

CREATE TABLE users (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),

  -- Identity
  --
  -- Plain varchar, deliberately. An earlier version used the citext extension
  -- for automatic case-insensitivity, but a custom column type is invisible
  -- machinery: reading the Java code gives you no hint that "Bob@x.com" and
  -- "bob@x.com" are the same account.
  --
  -- Instead the application lowercases the address before saving or looking it
  -- up, so the rule is written down where you can see it, and the unique index
  -- on lower(email) below enforces it even if some code path forgets.
  email              varchar(255) NOT NULL,
  email_verified_at  timestamptz,
  -- Null is valid: a user who signed up purely with Google has no password.
  password_hash      text,
  username           varchar(30) NOT NULL,
  display_name       varchar(80) NOT NULL,
  avatar_media_id    uuid,          -- FK added in V6, after media_assets exists
  bio                varchar(500),

  -- This column is load-bearing. It decides what "today" means for the
  -- once-per-day mood check-in, and how appointment times are displayed.
  -- Always an IANA name like 'Asia/Kolkata', never a raw UTC offset, because
  -- offsets change with daylight saving and IANA names do not.
  timezone           varchar(64) NOT NULL DEFAULT 'UTC',
  locale             varchar(16) NOT NULL DEFAULT 'en',

  -- ACTIVE | SUSPENDED | DELETED
  status             varchar(20) NOT NULL DEFAULT 'ACTIVE',

  -- Brute-force protection. Reset to 0 on any successful login.
  failed_login_count integer NOT NULL DEFAULT 0,
  locked_until       timestamptz,

  created_at         timestamptz NOT NULL DEFAULT now(),
  updated_at         timestamptz NOT NULL DEFAULT now(),
  -- Soft delete. We keep the row so that a deleted user's comments can still
  -- say "deleted user" instead of breaking foreign keys everywhere.
  deleted_at         timestamptz,

  CONSTRAINT users_username_unique UNIQUE (username),
  CONSTRAINT users_status_valid    CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DELETED')),
  -- Usernames appear in URLs, so restrict them to safe characters up front.
  CONSTRAINT users_username_format CHECK (username ~ '^[a-z0-9_]{3,30}$')
);

CREATE TRIGGER users_set_updated_at
  BEFORE UPDATE ON users
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Login looks up by email on every attempt, so it needs its own index.
-- (The UNIQUE constraints above already create indexes for email and username.)
-- The real guard against duplicate accounts differing only by letter case.
-- A functional unique index means the database refuses "Bob@x.com" when
-- "bob@x.com" already exists, whatever the application does.
CREATE UNIQUE INDEX users_email_unique_lower ON users (lower(email));

CREATE INDEX idx_users_status ON users (status) WHERE deleted_at IS NULL;


CREATE TABLE user_settings (
  -- The user id IS the primary key: exactly one settings row per user.
  user_id            uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,

  -- Theme is stored server-side, not in localStorage, so a user's chosen mood
  -- mode follows them to a new phone or browser.
  theme              varchar(20) NOT NULL DEFAULT 'LIGHT',
  -- An explicit user override for prefers-reduced-motion. Null means "just
  -- follow whatever the operating system says".
  reduced_motion     boolean,

  -- These two are jsonb because they are lists of on/off switches that we
  -- expect to grow. A new notification type should not require a migration.
  notification_prefs jsonb NOT NULL DEFAULT '{}'::jsonb,
  privacy_prefs      jsonb NOT NULL DEFAULT '{}'::jsonb,

  created_at         timestamptz NOT NULL DEFAULT now(),
  updated_at         timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT user_settings_theme_valid CHECK (
    theme IN ('LIGHT', 'DARK', 'TEAL_CALM', 'LAVENDER_DUSK', 'WARM_SAND')
  )
);

CREATE TRIGGER user_settings_set_updated_at
  BEFORE UPDATE ON user_settings
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
