-- V4: Everything to do with proving who you are, plus recorded consent.

CREATE TABLE oauth_identities (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id          uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  provider         varchar(30) NOT NULL,   -- 'google'
  provider_user_id varchar(255) NOT NULL,  -- the "sub" claim from the provider
  created_at       timestamptz NOT NULL DEFAULT now(),

  -- Stops one Google account from being attached to two MindSpace accounts.
  CONSTRAINT oauth_identities_provider_unique UNIQUE (provider, provider_user_id)
);

CREATE INDEX idx_oauth_identities_user ON oauth_identities (user_id);


-- Refresh tokens.
--
-- Two things worth understanding here:
--
-- 1. We store a SHA-256 hash, never the token itself. If this table leaked,
--    the rows would not let an attacker log in as anyone.
--
-- 2. replaced_by_token_id builds a chain. Normal rotation: token A is used
--    once, gets revoked, and points at its replacement B. If token A is ever
--    presented again after being revoked, that means someone kept a copy, so
--    we revoke the whole chain and force a fresh login. This is standard
--    refresh-token reuse detection and it is the reason rotation is worth
--    doing at all.
CREATE TABLE refresh_tokens (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id              uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash           varchar(64) NOT NULL,
  expires_at           timestamptz NOT NULL,
  revoked_at           timestamptz,
  replaced_by_token_id uuid REFERENCES refresh_tokens(id) ON DELETE SET NULL,

  -- Shown to the user on the "connected devices" settings screen so they can
  -- recognise and sign out a session they do not remember.
  user_agent           varchar(400),
  -- Stored as text, not the Postgres inet type. inet would give free
  -- validation, but mapping it in JPA needs a custom Hibernate type, and a
  -- custom type is exactly the kind of hidden machinery that makes a
  -- codebase hard to read. varchar(45) fits any IPv4 or IPv6 address.
  ip_address           varchar(45),
  created_at           timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT refresh_tokens_hash_unique UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_user_active
  ON refresh_tokens (user_id, expires_at)
  WHERE revoked_at IS NULL;


-- Single-use tokens for email verification and password reset.
-- Same rule as refresh tokens: hashed at rest, and used_at makes replay
-- impossible even before the token expires.
CREATE TABLE email_verification_tokens (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash varchar(64) NOT NULL,
  expires_at timestamptz NOT NULL,
  used_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT email_verification_tokens_hash_unique UNIQUE (token_hash)
);

CREATE TABLE password_reset_tokens (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash varchar(64) NOT NULL,
  expires_at timestamptz NOT NULL,
  used_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT password_reset_tokens_hash_unique UNIQUE (token_hash)
);

CREATE INDEX idx_email_verification_tokens_user ON email_verification_tokens (user_id);
CREATE INDEX idx_password_reset_tokens_user     ON password_reset_tokens (user_id);


-- Recorded consent.
--
-- Why versioned: "the user agreed to the privacy policy" is not useful on its
-- own. We need to know WHICH version they agreed to, because when the policy
-- changes we have to ask again. Storing document_version makes that a query
-- instead of a guess. This matters more than usual here because the platform
-- handles health data.
CREATE TABLE consents (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id          uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  consent_type     varchar(40) NOT NULL,
  document_version varchar(20) NOT NULL,
  granted_at       timestamptz NOT NULL DEFAULT now(),
  revoked_at       timestamptz,
  ip_address       varchar(45),

  CONSTRAINT consents_type_valid CHECK (
    consent_type IN ('TERMS_OF_SERVICE', 'PRIVACY_POLICY',
                     'HEALTH_DATA_PROCESSING', 'CLINICAL_NOTES')
  )
);

CREATE INDEX idx_consents_user_type ON consents (user_id, consent_type);
