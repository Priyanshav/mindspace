-- Repeatable migration: which permissions each role holds.
--
-- Flyway re-runs this file whenever its checksum changes, so changing what a
-- role can do means editing this one file - no new migration, no manual SQL in
-- production. The roles, permissions and plans themselves are created by
-- V21__reference_roles_permissions_plans.sql, because the demo seed needs them
-- to exist earlier than a repeatable migration runs.
--
-- The DELETE before each block makes this file the single source of truth:
-- removing a code from a list actually revokes it on the next deploy, instead
-- of leaving an orphaned grant behind forever.
--
-- It is written as one block per role, repetitively and on purpose - you can
-- read any single block and know exactly what that role can do without
-- cross-referencing anything.

-- ---------------------------------------------------------------------------
-- Role -> permission assignments
--
-- Written as one INSERT ... SELECT per role against a list of permission
-- codes. It is a little repetitive, which is on purpose: you can read any
-- single block and know exactly what that role can do, without cross-
-- referencing anything.
--
-- The DELETE before each block means this file is the single source of truth.
-- Removing a code from a list actually revokes it on the next deploy, rather
-- than leaving an orphaned grant behind forever.
-- ---------------------------------------------------------------------------

-- SUPER_ADMIN: everything EXCEPT the clinical and mood-note permissions.
-- The NOT IN list below is the enforcement of the privacy promise: the owner
-- of the platform genuinely cannot read patients' session notes or private
-- mood entries, because no role grants it.
DELETE FROM role_permissions WHERE role_id = (SELECT id FROM roles WHERE code = 'SUPER_ADMIN');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'SUPER_ADMIN'
  AND p.code NOT IN (
    'clinicalnote:write:own',
    'clinicalnote:read:own',
    'clinicalnote:read:shared',
    'mood:read:granted',
    'psychiatrist:application:submit'
  );

-- MODERATOR: content review only. No billing, no PII, no clinical data,
-- no audit log, no role management.
DELETE FROM role_permissions WHERE role_id = (SELECT id FROM roles WHERE code = 'MODERATOR');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'MODERATOR'
  AND p.code IN (
    'feed:read:public', 'post:create', 'post:update:own', 'post:delete:own',
    'comment:create', 'comment:delete:own', 'like:toggle', 'save:toggle',
    'follow:toggle', 'report:create',
    'moderation:queue:read', 'moderation:action:apply', 'safety:events:read',
    'psychiatrist:directory:read',
    'exercise:read', 'exercise:complete',
    -- Reviewing user uploads is a moderation job. Note this is NOT
    -- content:publish:official - a moderator judges other people's uploads
    -- but does not publish platform content.
    'content:read:published', 'content:review:user-uploads',
    'mood:write:own', 'mood:read:own', 'mood:share:own',
    'chatbot:message',
    'profile:write:own', 'settings:write:own', 'data:export:own',
    'account:delete:own', 'billing:self:manage'
  );

-- PSYCHIATRIST_PENDING: a waiting room. They can finish their application and
-- manage their own login, and nothing else.
DELETE FROM role_permissions WHERE role_id = (SELECT id FROM roles WHERE code = 'PSYCHIATRIST_PENDING');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'PSYCHIATRIST_PENDING'
  AND p.code IN (
    'feed:read:public',
    'content:read:published',
    'psychiatrist:application:submit',
    'profile:write:own', 'settings:write:own',
    'data:export:own', 'account:delete:own'
  );

-- PSYCHIATRIST_VERIFIED: a practising clinician.
DELETE FROM role_permissions WHERE role_id = (SELECT id FROM roles WHERE code = 'PSYCHIATRIST_VERIFIED');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'PSYCHIATRIST_VERIFIED'
  AND p.code IN (
    'feed:read:public', 'post:create', 'post:update:own', 'post:delete:own',
    'comment:create', 'comment:delete:own', 'like:toggle', 'save:toggle',
    'follow:toggle', 'report:create',
    'psychiatrist:profile:write:own', 'psychiatrist:directory:read',
    'availability:write:own',
    'appointment:manage:own', 'appointment:read:own',
    'clinicalnote:write:own', 'clinicalnote:read:own',
    'mood:read:granted',
    'mood:write:own', 'mood:read:own', 'mood:share:own',
    'exercise:read', 'exercise:complete', 'exercise:author',
    'content:read:published', 'content:upload:user', 'playlist:write:own',
    'chatbot:message',
    'profile:write:own', 'settings:write:own', 'data:export:own',
    'account:delete:own', 'billing:self:manage'
  );

-- USER: the standard patient account.
DELETE FROM role_permissions WHERE role_id = (SELECT id FROM roles WHERE code = 'USER');
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'USER'
  AND p.code IN (
    'feed:read:public', 'post:create', 'post:update:own', 'post:delete:own',
    'comment:create', 'comment:delete:own', 'like:toggle', 'save:toggle',
    'follow:toggle', 'report:create',
    'psychiatrist:application:submit', 'psychiatrist:directory:read',
    'appointment:write:own', 'appointment:read:own',
    'clinicalnote:read:shared',
    'mood:write:own', 'mood:read:own', 'mood:share:own',
    'exercise:read', 'exercise:complete',
    'content:read:published', 'content:upload:user', 'playlist:write:own',
    'chatbot:message',
    'profile:write:own', 'settings:write:own', 'data:export:own',
    'account:delete:own', 'billing:self:manage'
  );

-- Note on GUEST: there is no GUEST role and no guest user rows. "Guest" means
-- an unauthenticated request, and SecurityConfig allows exactly the handful of
-- public endpoints it needs. Modelling it as a role would have meant issuing
-- tokens to people who have not signed in.
