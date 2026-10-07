-- V7: The social feed.

CREATE TABLE posts (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  author_user_id   uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  caption          varchar(2200),

  visibility        varchar(15) NOT NULL DEFAULT 'PUBLIC',   -- PUBLIC | FOLLOWERS | PRIVATE
  moderation_status varchar(15) NOT NULL DEFAULT 'APPROVED', -- PENDING | APPROVED | REJECTED

  -- Denormalised counters.
  --
  -- Why: the feed shows 20 posts at a time and each one needs a like count and
  -- a comment count. Doing that with COUNT(*) subqueries means 40 extra
  -- aggregate scans per page load, which is the single easiest way to make a
  -- feed slow. We keep these columns in step inside the same transaction that
  -- inserts or deletes the like/comment, so they cannot drift.
  like_count       integer NOT NULL DEFAULT 0,
  comment_count    integer NOT NULL DEFAULT 0,

  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now(),
  deleted_at       timestamptz,

  CONSTRAINT posts_visibility_valid CHECK (visibility IN ('PUBLIC', 'FOLLOWERS', 'PRIVATE')),
  CONSTRAINT posts_moderation_valid CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED')),
  CONSTRAINT posts_counts_not_negative CHECK (like_count >= 0 AND comment_count >= 0)
);

CREATE TRIGGER posts_set_updated_at
  BEFORE UPDATE ON posts
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();


-- A post can hold several images/videos shown as a swipeable carousel, so the
-- link is a separate table with an explicit ordering column.
CREATE TABLE post_media (
  post_id        uuid NOT NULL REFERENCES posts(id)        ON DELETE CASCADE,
  media_asset_id uuid NOT NULL REFERENCES media_assets(id) ON DELETE CASCADE,
  position       smallint NOT NULL,
  PRIMARY KEY (post_id, media_asset_id),

  CONSTRAINT post_media_position_sane CHECK (position >= 0 AND position < 10)
);


CREATE TABLE comments (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  post_id           uuid NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  author_user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  -- Self-reference for replies. The UI only renders one level deep; we do not
  -- build an unbounded comment tree because it is hard to moderate and hard to
  -- read, especially in an emotionally sensitive context.
  parent_comment_id uuid REFERENCES comments(id) ON DELETE CASCADE,

  body              varchar(1000) NOT NULL,
  moderation_status varchar(15) NOT NULL DEFAULT 'APPROVED',

  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  deleted_at        timestamptz,

  CONSTRAINT comments_moderation_valid CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE TRIGGER comments_set_updated_at
  BEFORE UPDATE ON comments
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX idx_comments_post ON comments (post_id, created_at) WHERE deleted_at IS NULL;


-- Likes.
--
-- target_type + target_id lets one table cover both post likes and comment
-- likes. The unique constraint is the important part: it makes double-liking
-- physically impossible, so a double-tap or two open tabs cannot inflate a
-- count. The application catches the resulting conflict and treats it as
-- "already liked" instead of an error.
CREATE TABLE likes (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  target_type varchar(10) NOT NULL,   -- POST | COMMENT
  target_id   uuid NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT likes_target_valid CHECK (target_type IN ('POST', 'COMMENT')),
  CONSTRAINT likes_one_per_user_per_target UNIQUE (user_id, target_type, target_id)
);

CREATE INDEX idx_likes_target ON likes (target_type, target_id);


CREATE TABLE saves (
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  post_id    uuid NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, post_id)
);


CREATE TABLE follows (
  follower_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  followee_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at       timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (follower_user_id, followee_user_id),

  -- Following yourself would put your own posts in your feed twice.
  CONSTRAINT follows_no_self CHECK (follower_user_id <> followee_user_id)
);

-- "Whose posts should I see?" needs follower -> followee (the PK covers it).
-- "Who follows this person?" needs the reverse direction.
CREATE INDEX idx_follows_followee ON follows (followee_user_id);
