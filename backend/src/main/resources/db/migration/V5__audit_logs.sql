-- V5: The audit log.
--
-- Every privileged action writes exactly one row here: who did it, what they
-- did it to, when, and why. This is append-only by convention - nothing in the
-- application ever issues an UPDATE or DELETE against this table.
--
-- This table has NO foreign keys at all, which is deliberate and worth
-- explaining, because it looks like an oversight.
--
-- Reason 1 - target_id points at different tables. One log table has to
-- reference users, posts, appointments and practitioner applications. There is
-- no single table to point at.
--
-- Reason 2 - an audit record must outlive its subject. With
-- "actor_user_id REFERENCES users(id) ON DELETE SET NULL", deleting an account
-- would blank out who performed every action they ever took. Losing the
-- accountability trail when the evidence is removed defeats the purpose of
-- having one.
--
-- Reason 3 - a practical one we hit in testing. Audit entries are written in
-- their own transaction (see AuditLogWriter) so that a rolled-back action still
-- leaves a trace. During sign-up the actor is the brand-new user, who has not
-- been committed yet, so a foreign key check against users could not see them
-- and the INSERT failed - which failed the entire sign-up. Treating audit rows
-- as independent facts rather than as related records removes that whole class
-- of problem.
--
-- The trade-off is accepted knowingly: actor_user_id may name a user who no
-- longer exists. For an append-only record of what happened, that is the
-- correct behaviour rather than a defect.
CREATE TABLE audit_logs (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),

  -- Not a foreign key; see the note above.
  -- Null only for actions taken by a scheduled job rather than a person.
  actor_user_id uuid,

  -- e.g. 'ROLE_ASSIGNED', 'POST_REMOVED', 'PSYCHIATRIST_APPROVED'
  action        varchar(60) NOT NULL,
  target_type   varchar(40) NOT NULL,
  target_id     uuid,

  -- Required by the application for destructive admin actions. A takedown
  -- without a stated reason is not reviewable later.
  reason        text,

  -- Anything action-specific, e.g. {"from":"USER","to":"MODERATOR"}.
  metadata      jsonb NOT NULL DEFAULT '{}'::jsonb,
  -- Stored as text, not the Postgres inet type. inet would give free
  -- validation, but mapping it in JPA needs a custom Hibernate type, and a
  -- custom type is exactly the kind of hidden machinery that makes a
  -- codebase hard to read. varchar(45) fits any IPv4 or IPv6 address.
  ip_address    varchar(45),
  created_at    timestamptz NOT NULL DEFAULT now()
);

-- "What has been done to this thing?" - the common support question.
CREATE INDEX idx_audit_logs_target ON audit_logs (target_type, target_id, created_at DESC);
-- "What has this admin been doing?" - the common oversight question.
CREATE INDEX idx_audit_logs_actor  ON audit_logs (actor_user_id, created_at DESC);
CREATE INDEX idx_audit_logs_action ON audit_logs (action, created_at DESC);
