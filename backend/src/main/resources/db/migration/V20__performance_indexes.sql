-- V20: Indexes that exist for specific known queries.
--
-- Everything here was added because a real screen needs it, not on the general
-- principle that indexes are good. Each one names the query it serves, so a
-- future developer can tell whether it is still earning its keep. Indexes cost
-- write performance and disk, so unexplained ones tend to accumulate forever.

-- FEED: "posts by the people I follow, newest first".
-- Partial, because deleted and unapproved posts are never in a feed and there
-- is no reason to index them.
CREATE INDEX idx_posts_feed
  ON posts (author_user_id, created_at DESC)
  WHERE deleted_at IS NULL AND moderation_status = 'APPROVED';

-- PROFILE: "this person's own posts, newest first" (includes their pending
-- ones, because you can see your own post while it is in review).
CREATE INDEX idx_posts_author_all
  ON posts (author_user_id, created_at DESC)
  WHERE deleted_at IS NULL;

-- DIRECTORY: "verified practitioners who take new patients, filtered by
-- specialty or language".
-- GIN indexes are what make the array "contains" filter fast; a plain btree
-- index cannot answer "does this array contain 'anxiety'".
CREATE INDEX idx_psychiatrist_specialties_gin ON psychiatrist_profiles USING gin (specialties);
CREATE INDEX idx_psychiatrist_languages_gin   ON psychiatrist_profiles USING gin (languages);

CREATE INDEX idx_psychiatrist_directory
  ON psychiatrist_profiles (accepting_new_patients, session_rate_cents)
  WHERE verification_status = 'APPROVED';

-- SEARCH: case-insensitive "starts with" matching on names and usernames.
-- text_pattern_ops is what allows an index to serve a LIKE 'abc%' query.
CREATE INDEX idx_users_display_name_search
  ON users (lower(display_name) text_pattern_ops)
  WHERE deleted_at IS NULL AND status = 'ACTIVE';

-- ADMIN ANALYTICS: "signups per day".
CREATE INDEX idx_users_created_at ON users (created_at);

-- DASHBOARD: "did this user already log a mood today?" is served by the index
-- created in V13. This one serves the admin engagement metric
-- "how many entries were written this week", which is a different question.
CREATE INDEX idx_mood_entries_date ON mood_entries (entry_date);
