-- V19: In-app notifications, and direct messages between a patient and their
-- own psychiatrist.

CREATE TABLE notifications (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,

  type       varchar(50) NOT NULL,   -- e.g. 'APPOINTMENT_CONFIRMED'
  title      varchar(200) NOT NULL,
  body       varchar(600),
  -- Where clicking the notification should take the user, e.g.
  -- '/appointments/<id>'. A relative path, not a full URL, so the same row
  -- works in local, staging and production.
  link_url   varchar(300),

  read_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

-- The bell icon needs an unread count on every page load, so the unread case
-- gets its own small partial index rather than scanning all history.
CREATE INDEX idx_notifications_unread
  ON notifications (user_id, created_at DESC)
  WHERE read_at IS NULL;
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);


-- Direct messages.
--
-- Scope note: this is intentionally NOT a general messaging system. A
-- conversation may only be created between a patient and a practitioner who
-- already have an appointment together, which is enforced in the service
-- layer. That keeps the platform from becoming a place strangers can message
-- vulnerable people.
CREATE TABLE conversations (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  -- Denormalised so the inbox can sort without joining messages.
  last_message_at timestamptz,
  created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE conversation_participants (
  conversation_id uuid NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
  user_id         uuid NOT NULL REFERENCES users(id)         ON DELETE CASCADE,
  last_read_at    timestamptz,
  joined_at       timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (conversation_id, user_id)
);

CREATE INDEX idx_conversation_participants_user ON conversation_participants (user_id);

CREATE TABLE messages (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  conversation_id uuid NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
  sender_user_id  uuid NOT NULL REFERENCES users(id)         ON DELETE CASCADE,

  -- Encrypted at rest. A patient messaging their psychiatrist is clinical
  -- communication, so it gets the same protection as session notes.
  body_encrypted  text NOT NULL,
  created_at      timestamptz NOT NULL DEFAULT now(),
  deleted_at      timestamptz
);

CREATE INDEX idx_messages_conversation ON messages (conversation_id, created_at DESC);
