-- V6: One table for every uploaded file in the whole platform.
--
-- Post images, content-library videos, guided-meditation audio, profile
-- avatars, and psychiatrist licence documents all live here. We resisted the
-- temptation to give each feature its own media table, because upload,
-- validation, virus scanning, transcoding, and signed-URL generation are
-- identical for all of them. One table means one upload pipeline to get right.
--
-- Note what is NOT here: a public URL. The application never stores or exposes
-- a raw storage URL. It stores the storage_key and mints a short-lived signed
-- URL on demand, so a leaked link stops working within minutes.
CREATE TABLE media_assets (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,

  kind              varchar(10) NOT NULL,   -- IMAGE | VIDEO | AUDIO | DOCUMENT

  -- Path inside the object storage bucket, e.g. 'posts/2026/09/<uuid>.mp4'.
  storage_key       text NOT NULL,
  -- The type we determined by inspecting the file's actual bytes, not the
  -- type the browser claimed. Never trust a client-supplied Content-Type.
  mime_type         varchar(120) NOT NULL,
  size_bytes        bigint NOT NULL,

  -- Populated by the worker after inspection. Null until then.
  duration_seconds  integer,
  width             integer,
  height            integer,
  thumbnail_key     text,

  -- PENDING -> PROCESSING -> READY | FAILED
  -- The UI shows a "still processing" state instead of a broken player while
  -- this is not READY.
  transcode_status  varchar(15) NOT NULL DEFAULT 'PENDING',
  transcode_error   text,

  -- SHA-256 of the uploaded bytes. Lets us detect duplicate uploads and gives
  -- the virus-scan hook something stable to record a verdict against.
  checksum          varchar(64),
  virus_scan_status varchar(15) NOT NULL DEFAULT 'PENDING',

  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  deleted_at        timestamptz,

  CONSTRAINT media_assets_kind_valid  CHECK (kind IN ('IMAGE', 'VIDEO', 'AUDIO', 'DOCUMENT')),
  CONSTRAINT media_assets_size_sane   CHECK (size_bytes > 0),
  CONSTRAINT media_assets_transcode_valid CHECK (
    transcode_status IN ('PENDING', 'PROCESSING', 'READY', 'FAILED', 'SKIPPED')
  ),
  CONSTRAINT media_assets_virus_valid CHECK (
    virus_scan_status IN ('PENDING', 'CLEAN', 'INFECTED', 'SKIPPED')
  ),
  CONSTRAINT media_assets_storage_key_unique UNIQUE (storage_key)
);

CREATE TRIGGER media_assets_set_updated_at
  BEFORE UPDATE ON media_assets
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX idx_media_assets_owner ON media_assets (owner_user_id, created_at DESC);
-- The worker polls for work using this.
CREATE INDEX idx_media_assets_pending
  ON media_assets (transcode_status)
  WHERE transcode_status IN ('PENDING', 'PROCESSING');

-- Deferred from V2: users.avatar_media_id could not reference a table that did
-- not exist yet. ON DELETE SET NULL so deleting an image blanks the avatar
-- rather than deleting the person.
ALTER TABLE users
  ADD CONSTRAINT users_avatar_media_fk
  FOREIGN KEY (avatar_media_id) REFERENCES media_assets(id) ON DELETE SET NULL;
