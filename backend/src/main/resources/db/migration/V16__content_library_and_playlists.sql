-- V16: The video and music library.
--
-- Both platform-curated content and user uploads live in one table, separated
-- by the "source" column. The reason for one table rather than two: the player,
-- the playlist logic, the favourites, the search and the signed-URL streaming
-- are identical for both. The only difference is who may publish, and that is
-- a permission check, not a schema difference.
CREATE TABLE content_items (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  title             varchar(200) NOT NULL,
  description       varchar(2000),

  kind              varchar(10) NOT NULL,   -- VIDEO | AUDIO
  source            varchar(10) NOT NULL,   -- OFFICIAL | USER

  owner_user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  media_asset_id    uuid NOT NULL REFERENCES media_assets(id) ON DELETE RESTRICT,

  visibility        varchar(15) NOT NULL DEFAULT 'PUBLIC',
  -- User uploads are forced to PENDING by the service layer. Official content
  -- can be published immediately by a SUPER_ADMIN.
  moderation_status varchar(15) NOT NULL DEFAULT 'PENDING',
  published_at      timestamptz,

  duration_seconds  integer,
  view_count        bigint NOT NULL DEFAULT 0,

  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  deleted_at        timestamptz,

  CONSTRAINT content_items_kind_valid       CHECK (kind IN ('VIDEO', 'AUDIO')),
  CONSTRAINT content_items_source_valid     CHECK (source IN ('OFFICIAL', 'USER')),
  CONSTRAINT content_items_visibility_valid CHECK (visibility IN ('PUBLIC', 'FOLLOWERS', 'PRIVATE')),
  CONSTRAINT content_items_moderation_valid CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED')),
  CONSTRAINT content_items_views_sane       CHECK (view_count >= 0)
);

CREATE TRIGGER content_items_set_updated_at
  BEFORE UPDATE ON content_items
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- The browse/listing query: approved, published, newest first.
CREATE INDEX idx_content_items_browse
  ON content_items (kind, published_at DESC)
  WHERE moderation_status = 'APPROVED' AND deleted_at IS NULL;
CREATE INDEX idx_content_items_owner ON content_items (owner_user_id, created_at DESC);
-- The moderation queue.
CREATE INDEX idx_content_items_pending
  ON content_items (created_at)
  WHERE moderation_status = 'PENDING';


CREATE TABLE content_tags (
  content_item_id uuid NOT NULL REFERENCES content_items(id) ON DELETE CASCADE,
  tag             varchar(40) NOT NULL,
  PRIMARY KEY (content_item_id, tag)
);

CREATE INDEX idx_content_tags_tag ON content_tags (tag);


CREATE TABLE playlists (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name          varchar(120) NOT NULL,
  visibility    varchar(15) NOT NULL DEFAULT 'PRIVATE',
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT playlists_visibility_valid CHECK (visibility IN ('PUBLIC', 'PRIVATE'))
);

CREATE TRIGGER playlists_set_updated_at
  BEFORE UPDATE ON playlists
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX idx_playlists_owner ON playlists (owner_user_id);


CREATE TABLE playlist_items (
  playlist_id     uuid NOT NULL REFERENCES playlists(id)     ON DELETE CASCADE,
  content_item_id uuid NOT NULL REFERENCES content_items(id) ON DELETE CASCADE,
  position        smallint NOT NULL,
  added_at        timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (playlist_id, content_item_id),

  CONSTRAINT playlist_items_position_sane CHECK (position >= 0)
);


CREATE TABLE content_favorites (
  user_id         uuid NOT NULL REFERENCES users(id)          ON DELETE CASCADE,
  content_item_id uuid NOT NULL REFERENCES content_items(id)  ON DELETE CASCADE,
  created_at      timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, content_item_id)
);
