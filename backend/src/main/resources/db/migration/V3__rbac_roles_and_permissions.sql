-- V3: Role-based access control.
--
-- The design in one sentence: a user has roles, a role is a named bundle of
-- permissions, and the application only ever checks permissions.
--
-- Why not just check role names in the code? Because then "let moderators also
-- see safety events" means editing and redeploying Java. With this shape it is
-- one row in role_permissions. The application code never changes.

CREATE TABLE roles (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  -- Stable machine name, e.g. 'SUPER_ADMIN'. Code refers to this, never to the
  -- display name.
  code        varchar(40) NOT NULL,
  name        varchar(80) NOT NULL,
  description text,
  -- System roles are created by the seed migration and must not be deleted by
  -- an admin, or people could lock themselves out of their own platform.
  is_system   boolean NOT NULL DEFAULT true,
  created_at  timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT roles_code_unique UNIQUE (code)
);

CREATE TABLE permissions (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  -- Format is 'resource:action' or 'resource:action:scope',
  -- e.g. 'post:create', 'appointment:write:own'.
  -- The ':own' suffix is a reminder that a row-level ownership check is also
  -- required; the permission alone is never enough.
  code        varchar(60) NOT NULL,
  description text NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT permissions_code_unique UNIQUE (code)
);

CREATE TABLE role_permissions (
  role_id       uuid NOT NULL REFERENCES roles(id)       ON DELETE CASCADE,
  permission_id uuid NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
  PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_roles (
  user_id            uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role_id            uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
  -- Who granted this, so a surprise SUPER_ADMIN can always be traced back to a
  -- person. Null only for the seeded bootstrap admin.
  granted_by_user_id uuid REFERENCES users(id) ON DELETE SET NULL,
  granted_at         timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, role_id)
);

-- Login expands roles into a flat permission set, so this join runs on every
-- token mint and needs to be fast in both directions.
CREATE INDEX idx_user_roles_role ON user_roles (role_id);
CREATE INDEX idx_role_permissions_permission ON role_permissions (permission_id);
