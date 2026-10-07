-- V8: Content moderation.
--
-- Three tables because there are three genuinely different things happening:
--
--   moderation_flags   - a signal that something MIGHT be wrong (automated
--                        keyword or NSFW check, or a user report arriving)
--   reports            - a specific person formally reporting something
--   moderation_actions - what a human moderator actually decided to do
--
-- Keeping them apart means we can tune the automated flagging thresholds
-- without touching the record of human decisions, and we can show a moderator
-- "3 automated flags and 2 user reports" as separate evidence.

CREATE TABLE moderation_flags (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  target_type varchar(20) NOT NULL,   -- POST | COMMENT | CONTENT_ITEM | USER
  target_id   uuid NOT NULL,

  source      varchar(20) NOT NULL,   -- AUTO_KEYWORD | AUTO_NSFW | HUMAN_REPORT
  flag_type   varchar(40) NOT NULL,   -- e.g. 'SELF_HARM', 'NUDITY', 'HARASSMENT'
  -- Confidence from the automated check, 0.0 to 1.0. Null for human reports,
  -- because a person reporting something is not a probability.
  score       numeric(4,3),

  resolved_at timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT moderation_flags_source_valid CHECK (
    source IN ('AUTO_KEYWORD', 'AUTO_NSFW', 'HUMAN_REPORT')
  ),
  CONSTRAINT moderation_flags_score_range CHECK (score IS NULL OR (score >= 0 AND score <= 1))
);

-- The moderator queue: unresolved flags, newest first.
CREATE INDEX idx_moderation_flags_open
  ON moderation_flags (created_at DESC)
  WHERE resolved_at IS NULL;
CREATE INDEX idx_moderation_flags_target ON moderation_flags (target_type, target_id);


CREATE TABLE reports (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  reporter_user_id  uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  target_type       varchar(20) NOT NULL,
  target_id         uuid NOT NULL,

  reason_code       varchar(40) NOT NULL,
  details           varchar(1000),
  status            varchar(15) NOT NULL DEFAULT 'OPEN',   -- OPEN | ACTIONED | DISMISSED
  created_at        timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT reports_status_valid CHECK (status IN ('OPEN', 'ACTIONED', 'DISMISSED')),
  -- One report per person per item. Stops a single user from filing the same
  -- report fifty times to make something look worse than it is.
  CONSTRAINT reports_one_per_user_per_target UNIQUE (reporter_user_id, target_type, target_id)
);

CREATE INDEX idx_reports_open ON reports (created_at DESC) WHERE status = 'OPEN';


CREATE TABLE moderation_actions (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  -- Deliberately NOT a foreign key; same reason as
  -- appointment_note_access_log.viewer_user_id, which explains it at length.
  -- Short version: NOT NULL plus ON DELETE SET NULL is a contradiction that
  -- makes the referenced user undeletable, and the record of who made a
  -- moderation decision has to outlive that person's account anyway.
  moderator_user_id   uuid NOT NULL,
  report_id           uuid REFERENCES reports(id) ON DELETE SET NULL,

  target_type         varchar(20) NOT NULL,
  target_id           uuid NOT NULL,
  action              varchar(20) NOT NULL,  -- REMOVE | RESTORE | WARN | SUSPEND | DISMISS

  -- Not nullable on purpose. Every moderation decision must carry a reason, so
  -- an appeal months later can be answered from the record.
  reason              text NOT NULL,
  created_at          timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT moderation_actions_action_valid CHECK (
    action IN ('REMOVE', 'RESTORE', 'WARN', 'SUSPEND', 'DISMISS')
  )
);

CREATE INDEX idx_moderation_actions_target ON moderation_actions (target_type, target_id, created_at DESC);
