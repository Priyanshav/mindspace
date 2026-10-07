-- V17: The AI chatbot's stored conversations, and the safety event log.

CREATE TABLE chat_conversations (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id         uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  started_at      timestamptz NOT NULL DEFAULT now(),
  last_message_at timestamptz,
  -- Set when the user clicks "clear my chat history".
  --
  -- The messages are NOT deleted. Everything older than this timestamp stops
  -- being shown to the user and stops being sent to the model, but the rows
  -- stay, because a conversation that raised a crisis flag must not be
  -- erasable by the person who raised it. Real deletion happens when the
  -- account is deleted, which cascades from users. This is a genuine tension
  -- between privacy and safety, resolved in favour of safety on purpose and
  -- stated plainly in the privacy notice rather than hidden.
  cleared_at      timestamptz
);

CREATE INDEX idx_chat_conversations_user ON chat_conversations (user_id, last_message_at DESC);


-- Chat messages are encrypted at rest with the same AES-GCM service used for
-- clinical notes. People tell a supportive chatbot things they would not post
-- publicly, so this is treated as sensitive data rather than as ordinary
-- application logs.
CREATE TABLE chat_messages (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  conversation_id uuid NOT NULL REFERENCES chat_conversations(id) ON DELETE CASCADE,

  -- USER or ASSISTANT. The system prompt is NOT stored per message; it lives
  -- in configuration, so changing it does not require rewriting history.
  role            varchar(10) NOT NULL,
  body_encrypted  text NOT NULL,
  token_count     integer,
  created_at      timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT chat_messages_role_valid CHECK (role IN ('USER', 'ASSISTANT'))
);

CREATE INDEX idx_chat_messages_conversation ON chat_messages (conversation_id, created_at);


-- Safety events.
--
-- Read this table's columns and notice what is missing: there is no message
-- text, no note text, no excerpt.
--
-- That is the entire point. When someone's message suggests self-harm, the
-- safety team needs to know that it happened, which user, how severe, and
-- whether it has been followed up. They do not need a permanent searchable
-- archive of people's worst moments, and building one would create a target
-- that should not exist. The user still sees the crisis resources immediately;
-- this row is only the operational trace.
CREATE TABLE safety_events (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id            uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,

  source             varchar(20) NOT NULL,  -- CHATBOT | POST | COMMENT | MOOD_ENTRY | MOOD_TREND
  severity           varchar(10) NOT NULL,  -- LOW | MEDIUM | HIGH
  -- What the platform did, e.g. 'CRISIS_BANNER_SHOWN'.
  action_taken       varchar(60) NOT NULL,

  detected_at        timestamptz NOT NULL DEFAULT now(),
  reviewed_by_user_id uuid REFERENCES users(id) ON DELETE SET NULL,
  reviewed_at        timestamptz,
  reviewer_note      text,

  CONSTRAINT safety_events_source_valid CHECK (
    source IN ('CHATBOT', 'POST', 'COMMENT', 'MOOD_ENTRY', 'MOOD_TREND')
  ),
  CONSTRAINT safety_events_severity_valid CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH'))
);

CREATE INDEX idx_safety_events_unreviewed
  ON safety_events (severity, detected_at DESC)
  WHERE reviewed_at IS NULL;
CREATE INDEX idx_safety_events_user ON safety_events (user_id, detected_at DESC);


-- Simple counters used for two things: the Free plan's daily chatbot message
-- allowance, and per-user rate limits that must survive a Redis restart.
--
-- period_start is the start of the counting window (midnight for a daily
-- counter), so a new day naturally starts a new row and yesterday's count
-- stops mattering without any reset job.
CREATE TABLE usage_counters (
  user_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  counter_key  varchar(50) NOT NULL,   -- e.g. 'chatbot.messages.daily'
  period_start date NOT NULL,
  count        integer NOT NULL DEFAULT 0,
  updated_at   timestamptz NOT NULL DEFAULT now(),

  PRIMARY KEY (user_id, counter_key, period_start),
  CONSTRAINT usage_counters_count_sane CHECK (count >= 0)
);

CREATE TRIGGER usage_counters_set_updated_at
  BEFORE UPDATE ON usage_counters
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
