-- V21: The roles, permissions and plans themselves.
--
-- Why this is a VERSIONED migration and not a repeatable one:
--
-- Flyway runs every versioned migration first, and only then runs repeatable
-- (R__) migrations. The demo seed in db/demo is versioned (V900) and looks up
-- role and plan ids by code, so those rows MUST exist before it runs. When
-- this content lived in R__reference_data.sql the demo seed silently inserted
-- zero user_roles rows - every seeded account signed in with no permissions at
-- all. Nothing errored; the JOIN just matched nothing.
--
-- So the rows live here, and only the role -> permission GRANTS stay
-- repeatable. Nothing else depends on the grants existing at migration time,
-- and keeping them editable in one file is the part that was actually worth
-- having.
--
-- Every statement is safe to re-run.

-- ---------------------------------------------------------------------------
-- Roles
-- ---------------------------------------------------------------------------
INSERT INTO roles (code, name, description, is_system) VALUES
  ('SUPER_ADMIN',           'Owner',                  'Full platform administration. Cannot read clinical notes or private mood notes.', true),
  ('MODERATOR',             'Moderator',              'Reviews reported content. No access to billing, PII or clinical data.', true),
  ('PSYCHIATRIST_PENDING',  'Psychiatrist (pending)', 'Applicant awaiting verification. Can only manage their own application.', true),
  ('PSYCHIATRIST_VERIFIED', 'Psychiatrist',           'Verified practitioner. Manages own availability, appointments and notes.', true),
  ('USER',                  'Member',                 'Standard patient account.', true)
ON CONFLICT (code) DO UPDATE
  SET name = EXCLUDED.name, description = EXCLUDED.description;

-- ---------------------------------------------------------------------------
-- Permissions
--
-- Naming: resource:action, with an optional :own or :granted scope suffix.
-- A ':own' suffix is a standing reminder that the permission alone is not
-- enough - the service must also confirm the row belongs to the caller.
-- ---------------------------------------------------------------------------
INSERT INTO permissions (code, description) VALUES
  -- Feed and social
  ('feed:read:public',              'View the public feed'),
  ('post:create',                   'Create a post'),
  ('post:update:own',               'Edit your own post'),
  ('post:delete:own',               'Delete your own post'),
  ('comment:create',                'Comment on a post'),
  ('comment:delete:own',            'Delete your own comment'),
  ('like:toggle',                   'Like or unlike a post or comment'),
  ('save:toggle',                   'Save or unsave a post'),
  ('follow:toggle',                 'Follow or unfollow a user'),
  ('report:create',                 'Report a post, comment or user'),

  -- Moderation
  ('moderation:queue:read',         'View the moderation queue'),
  ('moderation:action:apply',       'Remove, restore, warn or suspend'),
  ('safety:events:read',            'View safety events (no message content is stored)'),

  -- Psychiatrist lifecycle
  ('psychiatrist:application:submit',  'Submit or withdraw a practitioner application'),
  ('psychiatrist:verification:decide', 'Approve or reject a practitioner application'),
  ('psychiatrist:profile:write:own',   'Edit your own practitioner profile'),
  ('psychiatrist:directory:read',      'Browse the practitioner directory'),
  ('availability:write:own',           'Set your own availability'),

  -- Appointments
  ('appointment:write:own',         'Book, reschedule or cancel your own appointment as a patient'),
  ('appointment:manage:own',        'Accept, reject or reschedule an appointment you host'),
  ('appointment:read:own',          'View your own appointments'),

  -- Clinical notes. Deliberately no admin-level equivalent exists.
  ('clinicalnote:write:own',        'Write a session note for an appointment you hosted'),
  ('clinicalnote:read:own',         'Read a session note you wrote'),
  ('clinicalnote:read:shared',      'Read a session note explicitly shared with you'),

  -- Mood tracking
  ('mood:write:own',                'Log or edit your own mood entry for today'),
  ('mood:read:own',                 'Read your own mood history'),
  ('mood:read:granted',             'Read a patient mood history you were explicitly granted'),
  ('mood:share:own',                'Grant or revoke sharing of your mood history'),

  -- Exercises
  ('exercise:read',                 'Browse the exercise library'),
  ('exercise:complete',             'Record an exercise completion'),
  ('exercise:author',               'Author an exercise, subject to moderation'),

  -- Content library
  ('content:read:published',        'Watch or listen to published content'),
  ('content:upload:user',           'Upload content, subject to moderation'),
  ('content:publish:official',      'Publish official platform content'),
  ('content:review:user-uploads',   'Approve or reject user uploads for the library'),
  ('playlist:write:own',            'Create and edit your own playlists'),

  -- Chatbot
  ('chatbot:message',               'Send a message to the AI assistant'),

  -- Own account
  ('profile:write:own',             'Edit your own profile'),
  ('settings:write:own',            'Change your own settings'),
  ('data:export:own',               'Export your own data'),
  ('account:delete:own',            'Delete your own account'),
  ('billing:self:manage',           'Manage your own subscription'),

  -- Administration
  ('user:role:assign',              'Assign or remove roles'),
  ('user:suspend',                  'Suspend or reinstate a user'),
  ('audit:log:read',                'Read the audit log'),
  ('analytics:admin:read',          'View platform analytics'),
  ('platform:config:write',         'Change platform configuration')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description;


-- ---------------------------------------------------------------------------
-- Subscription plans
--
-- The numbers in "features" are the real enforcement values, read by PlanGate.
-- PRICING.md documents them for humans; this is what the code obeys.
--
-- !! THE KEY NAMES BELOW MUST MATCH THE CONSTANTS IN PlanFeatures.java !!
--
-- This is not a style note. PlanFeatures deliberately falls back to the Free
-- tier answer for any key it cannot find, so a misspelled key here does not
-- throw, does not log, and does not break a page. It silently gives paying
-- customers the free limits.
--
-- That is exactly what happened during development: this block was written
-- with "chatbotMessagesPerDay" and "moodHistoryWeeks", while the code reads
-- "chatbotDailyMessages" and "moodHistoryDays". Every Premium subscriber would
-- have been capped at ten assistant messages and two weeks of mood history
-- while being charged $9 a month, and nothing anywhere would have said so.
--
-- The keys are validated at startup by PlanFeatureKeyValidator, which logs an
-- error naming any key it does not recognise. If you add a limit, add it in
-- three places: PlanFeatures.java, here, and PRICING.md.
-- ---------------------------------------------------------------------------
INSERT INTO plans (code, name, description, price_cents, currency, billing_interval, features) VALUES
  ('FREE', 'Free', 'Everything you need to start looking after yourself.', 0, 'USD', 'NONE',
   '{"chatbotDailyMessages": 15,
     "moodHistoryDays": 14,
     "contentUploads": 0,
     "exerciseLibraryFull": false,
     "priorityBooking": false,
     "exportData": false}'::jsonb),

  ('PREMIUM', 'Premium', 'Your full history, unlimited support chat, and priority booking.', 900, 'USD', 'MONTH',
   '{"chatbotDailyMessages": -1,
     "moodHistoryDays": -1,
     "contentUploads": 20,
     "exerciseLibraryFull": true,
     "priorityBooking": true,
     "exportData": true}'::jsonb),

  ('PSYCHIATRIST_LISTED', 'Practitioner listing', 'Free to list. A 15% platform fee applies to each completed appointment.', 0, 'USD', 'NONE',
   '{"chatbotDailyMessages": -1,
     "moodHistoryDays": -1,
     "contentUploads": 50,
     "exerciseLibraryFull": true,
     "priorityBooking": false,
     "exportData": true,
     "platformFeePercent": 15}'::jsonb)
ON CONFLICT (code) DO UPDATE
  SET name = EXCLUDED.name,
      description = EXCLUDED.description,
      price_cents = EXCLUDED.price_cents,
      features = EXCLUDED.features;

-- A note on the -1 convention used above: -1 means "no limit". We chose a
-- sentinel over null because every limit then has a value and PlanGate has one
-- simple rule - "if the limit is -1 allow it, otherwise compare" - instead of
-- a null check on every lookup.
--
-- A note on the Free tier's numbers. Free users keep unlimited mood CHECK-INS
-- and only lose the long history view; see PlanGate.moodHistoryDayLimit for
-- why charging for the ability to record how you feel would be indefensible
-- on a product like this. The chatbot is capped at 15 messages a day rather
-- than being Premium-only, because somebody having a bad night should not hit
-- a paywall.
