-- ===========================================================================
--  DEMO / SEED DATA - LOCAL AND STAGING ONLY
--
--  This file lives in classpath:db/demo, which is a SEPARATE Flyway location.
--  It is added to spring.flyway.locations by the dev and staging profiles
--  only. The production profile lists classpath:db/migration alone, so these
--  accounts physically cannot be created in production - not by a bad
--  environment variable, not by a mistyped profile.
--
--  The passwords are real Argon2id hashes of the credentials documented in
--  TEST_USERS.md. They are weak-by-design demo credentials and must be
--  removed or disabled before any real launch.
--
--  Everything below is written to be safe to re-run.
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- Accounts
--
-- Fixed UUIDs so that re-running this file updates the same rows, and so that
-- anything referring to these users (below, or in a manual test) has stable
-- ids to point at.
-- ---------------------------------------------------------------------------
INSERT INTO users (id, email, email_verified_at, password_hash, username, display_name,
                   bio, timezone, status)
VALUES
  ('d0000000-0000-4000-a000-000000000001', 'admin@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$fJKB7DJYCZyHi4FPzMrjpw$k5XNssLPelTu67XIW6DtfisMypUybU/fg93kGgLHuF4',
   'demo_admin', 'Ana (Owner)',
   'Platform owner account for local testing.', 'Europe/Lisbon', 'ACTIVE'),

  ('d0000000-0000-4000-a000-000000000002', 'moderator@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$2JZuO/OQdylLMYLMgTd/4Q$daV/fYYqapeDwDHbFZT179VFKtecMzBD1KpMuUL4gcE',
   'demo_mod', 'Marco (Moderator)',
   'Content moderation account for local testing.', 'Europe/Berlin', 'ACTIVE'),

  ('d0000000-0000-4000-a000-000000000003', 'doctor@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$IeweoPPgY/7RyQj2rK58Zg$ZodmOHdYhezGpq5kzSZmUQ1j+sbgmmNpzJ92UlQZfhU',
   'dr_okafor', 'Dr Amara Okafor',
   'Psychiatrist working with anxiety, burnout and sleep. Verified demo account.',
   'Europe/Berlin', 'ACTIVE'),

  ('d0000000-0000-4000-a000-000000000004', 'patient@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$LnHh5Bh6/72WdDuoqd5iGA$ulbg2SGrW01jooBFmkGI9L6/6MRuIwGy5IiCdCy4epQ',
   'demo_patient', 'Priya',
   'Ordinary member account, with a week of mood history already logged.',
   'Asia/Kolkata', 'ACTIVE'),

  ('d0000000-0000-4000-a000-000000000005', 'rohan.deshmukh@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$IeweoPPgY/7RyQj2rK58Zg$ZodmOHdYhezGpq5kzSZmUQ1j+sbgmmNpzJ92UlQZfhU',
   'dr_deshmukh', 'Dr Rohan Deshmukh',
   'Psychiatrist focusing on depression, stress, burnout and work-life balance.',
   'Asia/Kolkata', 'ACTIVE'),

  ('d0000000-0000-4000-a000-000000000006', 'elena.morales@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$IeweoPPgY/7RyQj2rK58Zg$ZodmOHdYhezGpq5kzSZmUQ1j+sbgmmNpzJ92UlQZfhU',
   'dr_morales', 'Dr Elena Morales',
   'Trauma-informed psychiatrist supporting adults through grief, PTSD and anxiety.',
   'America/New_York', 'ACTIVE'),

  ('d0000000-0000-4000-a000-000000000007', 'kenji.takahashi@mindspace.local', now(),
   '$argon2id$v=19$m=16384,t=2,p=1$IeweoPPgY/7RyQj2rK58Zg$ZodmOHdYhezGpq5kzSZmUQ1j+sbgmmNpzJ92UlQZfhU',
   'dr_takahashi', 'Dr Kenji Takahashi',
   'Psychiatrist specializing in sleep disorders, panic, OCD and adult ADHD.',
   'Asia/Tokyo', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
  SET password_hash = EXCLUDED.password_hash,
      display_name  = EXCLUDED.display_name,
      timezone      = EXCLUDED.timezone;

-- Settings rows. The demo accounts spread across the themes so signing in as
-- each one exercises a different palette.
--
-- There are six themes and four accounts, so this no longer covers all of
-- them, and it should not pretend to: LAVENDER_DUSK is not seeded on anybody.
-- Full coverage comes from scripts/browser/check-theme-completeness.mjs, which
-- applies every theme in a real browser and asserts that every palette
-- property resolves, and from scripts/check-colour-contrast.py, which checks
-- all six against WCAG AA. Seeded accounts are for looking at, not for proof.
INSERT INTO user_settings (user_id, theme)
VALUES
  -- HIGH_CONTRAST is deliberately on the admin account: it is the theme most
  -- likely to be left untested, and the easiest place to notice a colour that
  -- was only ever checked against the light palette.
  ('d0000000-0000-4000-a000-000000000001', 'HIGH_CONTRAST'),
  ('d0000000-0000-4000-a000-000000000002', 'DARK'),
  ('d0000000-0000-4000-a000-000000000003', 'WARM_SAND'),
  -- The patient is on the default theme on purpose. It is the account most
  -- screens get looked at through, so the theme most users will actually see
  -- is the one that gets the most accidental review.
  ('d0000000-0000-4000-a000-000000000004', 'LIGHT'),
  ('d0000000-0000-4000-a000-000000000005', 'TEAL_CALM'),
  ('d0000000-0000-4000-a000-000000000006', 'LAVENDER_DUSK'),
  ('d0000000-0000-4000-a000-000000000007', 'LIGHT')
ON CONFLICT (user_id) DO UPDATE SET theme = EXCLUDED.theme;

-- ---------------------------------------------------------------------------
-- Roles
--
-- Looked up by code rather than hardcoded, because role ids are generated by
-- R__reference_data.sql and differ between databases.
-- ---------------------------------------------------------------------------
INSERT INTO user_roles (user_id, role_id, granted_by_user_id)
SELECT u.id, r.id, NULL
FROM (VALUES
        ('d0000000-0000-4000-a000-000000000001'::uuid, 'SUPER_ADMIN'),
        ('d0000000-0000-4000-a000-000000000002'::uuid, 'MODERATOR'),
        ('d0000000-0000-4000-a000-000000000003'::uuid, 'PSYCHIATRIST_VERIFIED'),
        ('d0000000-0000-4000-a000-000000000004'::uuid, 'USER'),
        ('d0000000-0000-4000-a000-000000000005'::uuid, 'PSYCHIATRIST_VERIFIED'),
        ('d0000000-0000-4000-a000-000000000006'::uuid, 'PSYCHIATRIST_VERIFIED'),
        ('d0000000-0000-4000-a000-000000000007'::uuid, 'PSYCHIATRIST_VERIFIED')
     ) AS seed(user_id, role_code)
JOIN users u ON u.id = seed.user_id
JOIN roles r ON r.code = seed.role_code
ON CONFLICT (user_id, role_id) DO NOTHING;

-- Recorded consent, so the demo accounts look like real signed-up users.
INSERT INTO consents (user_id, consent_type, document_version)
SELECT u.id, t.consent_type, '2026-01'
FROM users u
CROSS JOIN (VALUES ('TERMS_OF_SERVICE'), ('PRIVACY_POLICY'), ('HEALTH_DATA_PROCESSING'))
     AS t(consent_type)
WHERE u.id::text LIKE 'd0000000-0000-4000-a000-%'
  AND NOT EXISTS (
    SELECT 1 FROM consents c
    WHERE c.user_id = u.id AND c.consent_type = t.consent_type
  );

-- ---------------------------------------------------------------------------
-- The verified practitioner, with availability
-- ---------------------------------------------------------------------------
INSERT INTO psychiatrist_profiles (
    id, user_id, license_number_encrypted, license_issuing_body,
    specialties, languages, bio, years_experience,
    session_rate_cents, currency, session_minutes, timezone,
    verification_status, verified_at, verified_by_user_id, accepting_new_patients)
VALUES
  (
    'd1000000-0000-4000-a000-000000000001',
    'd0000000-0000-4000-a000-000000000003',
    -- Placeholder. A real licence number is AES-GCM encrypted by the
    -- application; SQL cannot produce that, and putting a fake plaintext value
    -- here is clearer than pretending.
    'DEMO-NOT-REAL-ENCRYPTED-VALUE',
    'Demo Medical Board',
    ARRAY['anxiety', 'burnout', 'sleep', 'depression'],
    ARRAY['English', 'German'],
    'I work with adults on anxiety, burnout and sleep difficulties. Sessions are 50 minutes.',
    11, 9000, 'EUR', 50, 'Europe/Berlin',
    'APPROVED', now(), 'd0000000-0000-4000-a000-000000000001', true
  ),
  (
    'd1000000-0000-4000-a000-000000000002',
    'd0000000-0000-4000-a000-000000000005',
    'DEMO-NOT-REAL-ENCRYPTED-VALUE-2',
    'National Medical Commission',
    ARRAY['depression', 'burnout', 'stress', 'relationships'],
    ARRAY['English', 'Hindi', 'Marathi'],
    'I support working adults and students dealing with persistent low mood, stress, and emotional exhaustion. Practical, collaborative care.',
    9, 250000, 'INR', 50, 'Asia/Kolkata',
    'APPROVED', now(), 'd0000000-0000-4000-a000-000000000001', true
  ),
  (
    'd1000000-0000-4000-a000-000000000003',
    'd0000000-0000-4000-a000-000000000006',
    'DEMO-NOT-REAL-ENCRYPTED-VALUE-3',
    'American Board of Psychiatry',
    ARRAY['trauma', 'ptsd', 'anxiety', 'grief'],
    ARRAY['English', 'Spanish'],
    'Trauma-informed psychiatric care at your own pace. We focus on feeling safe first, then building steady everyday habits.',
    14, 14000, 'USD', 50, 'America/New_York',
    'APPROVED', now(), 'd0000000-0000-4000-a000-000000000001', true
  ),
  (
    'd1000000-0000-4000-a000-000000000004',
    'd0000000-0000-4000-a000-000000000007',
    'DEMO-NOT-REAL-ENCRYPTED-VALUE-4',
    'Japanese Society of Psychiatry',
    ARRAY['sleep', 'panic', 'ocd', 'adhd'],
    ARRAY['English', 'Japanese'],
    'Clear, structured sessions for sleep disruption, panic attacks, OCD, and adult ADHD. Bilingual care in English and Japanese.',
    8, 11000, 'USD', 45, 'Asia/Tokyo',
    'APPROVED', now(), 'd0000000-0000-4000-a000-000000000001', true
  )
ON CONFLICT (id) DO UPDATE
  SET verification_status = 'APPROVED',
      specialties = EXCLUDED.specialties;

-- Weekly availability: Monday to Friday for each verified practitioner.
-- day_of_week is 0 = Monday, matching the Monday-first week used everywhere
-- else in the product.
INSERT INTO availability_rules (psychiatrist_profile_id, day_of_week, start_time, end_time,
                                slot_minutes, timezone)
SELECT p.profile_id, day_number, p.start_t, p.end_t, p.slot_min, p.tz
FROM (VALUES
        ('d1000000-0000-4000-a000-000000000001'::uuid, TIME '09:00', TIME '17:00', 50, 'Europe/Berlin'),
        ('d1000000-0000-4000-a000-000000000002'::uuid, TIME '10:00', TIME '18:00', 50, 'Asia/Kolkata'),
        ('d1000000-0000-4000-a000-000000000003'::uuid, TIME '09:00', TIME '16:00', 50, 'America/New_York'),
        ('d1000000-0000-4000-a000-000000000004'::uuid, TIME '10:00', TIME '17:30', 45, 'Asia/Tokyo')
     ) AS p(profile_id, start_t, end_t, slot_min, tz)
CROSS JOIN generate_series(0, 4) AS day_number
WHERE NOT EXISTS (
  SELECT 1 FROM availability_rules ar
  WHERE ar.psychiatrist_profile_id = p.profile_id
);

-- One upcoming confirmed appointment, so the dashboard is not empty.
-- Placed three days out at 10:00 Berlin time.
INSERT INTO appointments (id, psychiatrist_profile_id, patient_user_id,
                          starts_at, ends_at, status, video_room_name,
                          price_cents, currency, patient_note)
VALUES (
    'd2000000-0000-4000-a000-000000000001',
    'd1000000-0000-4000-a000-000000000001',
    'd0000000-0000-4000-a000-000000000004',
    (CURRENT_DATE + 3) + TIME '10:00' AT TIME ZONE 'Europe/Berlin',
    (CURRENT_DATE + 3) + TIME '10:50' AT TIME ZONE 'Europe/Berlin',
    'CONFIRMED',
    'mindspace-demo-' || substr(md5('demo-appointment-1'), 1, 16),
    9000, 'EUR',
    'Been struggling to switch off in the evenings.')
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Mood history for the patient account
--
-- This is the part that makes the weekly graph worth looking at on first run.
--
-- Dates are relative to date_trunc('week', CURRENT_DATE), which in Postgres is
-- the MONDAY of the current week. So the seeded week always lines up with the
-- Monday-to-Sunday block the graph shows, whenever you happen to run it.
--
-- Note where the deliberate gap is: the PREVIOUS week is missing its
-- Thursday. It is in the previous week rather than the current one for a
-- practical reason - if the gap were on Thursday of the current week, it would
-- be invisible until Friday, because earlier in the week Thursday has simply
-- not happened yet and the graph correctly draws it as "upcoming" instead of
-- "missed". Putting it in a completed week means the "no data" rendering is
-- visible on first run whatever day you happen to start the app.
--
-- The current week is logged every day up to today, so the streak counter has
-- something honest to show.
-- ---------------------------------------------------------------------------
INSERT INTO mood_entries (user_id, entry_date, mood_score, note)
SELECT 'd0000000-0000-4000-a000-000000000004',
       (date_trunc('week', CURRENT_DATE)::date + seed.day_offset),
       seed.mood_score,
       seed.note
FROM (VALUES
        (0, 3, 'Slow start to the week. Not bad, not great.'),
        (1, 4, 'Went for a walk at lunch and it genuinely helped.'),
        (2, 5, 'Good session with Dr Okafor, and I slept properly for once.'),
        (3, 2, 'Tired and flat, but I did the breathing exercise twice.'),
        (4, 1, 'Rough day. Deadline moved up and I did not handle it well.'),
        (5, 3, 'Quiet. Caught up on sleep.'),
        (6, 4, 'Ready for Monday, almost.')
     ) AS seed(day_offset, mood_score, note)
-- Only seed days that have actually happened, so we never write a future date
-- and never claim the user logged a mood for a day they have not lived yet.
WHERE (date_trunc('week', CURRENT_DATE)::date + seed.day_offset) <= CURRENT_DATE
ON CONFLICT (user_id, entry_date) DO NOTHING;

-- The previous week, complete except for Thursday. This gives the "previous
-- week" navigation something to show, and is where the missing-day rendering
-- is demonstrated.
INSERT INTO mood_entries (user_id, entry_date, mood_score, note)
SELECT 'd0000000-0000-4000-a000-000000000004',
       (date_trunc('week', CURRENT_DATE)::date - 7 + seed.day_offset),
       seed.mood_score,
       seed.note
FROM (VALUES
        (0, 2, 'Dreading the week ahead.'),
        (1, 3, 'Okay. Managed to get out of the house.'),
        (2, 3, 'Steady day.'),
        -- day_offset 3 (Thursday) is intentionally absent: no entry logged.
        (4, 4, 'Called my sister, felt much lighter afterwards.'),
        (5, 5, 'Long breakfast, no alarm. More of this please.'),
        (6, 4, 'Quiet Sunday.')
     ) AS seed(day_offset, mood_score, note)
ON CONFLICT (user_id, entry_date) DO NOTHING;

-- There is deliberately no MOOD_LOG row in user_streaks.
--
-- The mood streak is counted from the mood_entries rows themselves, because
-- one entry per day IS the streak - the data already says everything needed.
-- Storing the number as well would give two sources of truth for one fact, and
-- the stored one would be the one that goes stale. user_streaks is used for
-- exercises, where a "day of activity" is not a single unique row and so
-- genuinely has to be tracked separately.

-- The patient shares their mood history with the practitioner, so the
-- opt-in path can be tested from the practitioner's side straight away.
INSERT INTO mood_share_grants (patient_user_id, psychiatrist_profile_id)
SELECT 'd0000000-0000-4000-a000-000000000004', 'd1000000-0000-4000-a000-000000000001'
WHERE NOT EXISTS (
  SELECT 1 FROM mood_share_grants
  WHERE patient_user_id = 'd0000000-0000-4000-a000-000000000004'
    AND psychiatrist_profile_id = 'd1000000-0000-4000-a000-000000000001'
    AND revoked_at IS NULL
);

-- ---------------------------------------------------------------------------
-- A few exercises, so the library is not empty
-- ---------------------------------------------------------------------------
INSERT INTO exercises (title, slug, kind, summary, body_markdown, duration_minutes,
                       difficulty, source, moderation_status, published_at)
VALUES
  ('Box breathing', 'box-breathing', 'BREATHING',
   'A four-count breathing pattern to steady yourself in a few minutes.',
   E'## How to do it\n\n1. Breathe in through your nose for 4 counts.\n2. Hold for 4 counts.\n3. Breathe out through your mouth for 4 counts.\n4. Hold for 4 counts.\n\nRepeat for 4 rounds. If 4 counts feels like too much, use 3. The pattern matters more than the number.',
   4, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Naming the thought', 'naming-the-thought', 'CBT_WORKSHEET',
   'Write down an anxious thought and look at it a little more closely.',
   E'## The situation\n\nWhat happened, in one sentence?\n\n## The thought\n\nWhat did you say to yourself?\n\n## The evidence\n\nWhat actually supports that thought? What does not?\n\n## A fairer version\n\nIf a friend described this to you, what would you say back to them?',
   10, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Five things around you', 'five-things-around-you', 'GROUNDING',
   'A short grounding exercise for when your head is somewhere else.',
   E'Look around you and name, out loud or in your head:\n\n- **5** things you can see\n- **4** things you can feel\n- **3** things you can hear\n- **2** things you can smell\n- **1** thing you can taste\n\nThere is no wrong answer, and it is fine to repeat one.',
   3, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Three lines before bed', 'three-lines-before-bed', 'JOURNAL_PROMPT',
   'A very short evening journal, designed to be easy on a bad day.',
   E'Three lines, no more:\n\n1. One thing that happened today.\n2. One thing that was harder than expected.\n3. One thing you are taking into tomorrow.\n\nIf you only manage one line, that still counts.',
   5, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('4-7-8 breathing', '4-7-8-breathing', 'BREATHING',
   'A longer exhale pattern to slow your heart rate and ease into rest.',
   E'## How to do it\n\n1. Breathe in quietly through your nose for 4 counts.\n2. Hold your breath gently for 7 counts.\n3. Breathe out steadily through your mouth for 8 counts.\n\nComplete 4 slow cycles. Let your shoulders drop on every exhale.',
   4, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Physiological sigh', 'physiological-sigh', 'BREATHING',
   'A double inhale followed by one long exhale to drop acute tension fast.',
   E'## How to do it\n\n1. Take a full breath in through your nose.\n2. Without exhaling, take one sharp top-up sip of air through your nose.\n3. Let it all go in one long, unhurried sigh out through your mouth.\n\nEven 3 to 5 sighs can noticeably settle your nervous system.',
   2, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Coherent breathing', 'coherent-breathing', 'BREATHING',
   'Equal 5-second inhales and exhales to bring your breath into a steady rhythm.',
   E'## How to do it\n\n1. Inhale smoothly for 5 seconds, letting your belly soften.\n2. Exhale smoothly for 5 seconds without pausing between breaths.\n\nThink of each breath as a continuous wave moving gently up and down.',
   5, 'INTERMEDIATE', 'OFFICIAL', 'APPROVED', now()),

  ('Progressive muscle relaxation', 'progressive-muscle-relaxation', 'GUIDED_MEDITATION',
   'Gently tense and release key muscle groups to notice what letting go feels like.',
   E'## Step by step\n\n1. Curl your hands into loose fists for 5 seconds, then release completely.\n2. Lift your shoulders toward your ears for 5 seconds, then let them fall.\n3. Unclench your jaw and soften your forehead for 10 seconds.\n4. Press your feet gently into the floor, then let your legs rest heavy.',
   8, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Two-minute body scan', 'two-minute-body-scan', 'GUIDED_MEDITATION',
   'A brief, gentle check-in from the top of your head down to your toes.',
   E'## Moving through the body\n\n1. Notice your forehead, eyes, and jaw — no need to fix anything, just soften.\n2. Feel the rise and fall of your chest and shoulders.\n3. Notice where your hands are resting.\n4. Feel the weight of your feet supported by the floor.',
   2, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('3-3-3 anchor', 'three-three-three-anchor', 'GROUNDING',
   'A quick sensory reset using sight, sound, and gentle movement.',
   E'## Look, listen, move\n\n1. Name **3** things you can see right now.\n2. Notice **3** distinct sounds around you.\n3. Gently move **3** parts of your body — roll your ankles, wiggle your fingers, or turn your head.',
   3, 'BEGINNER', 'OFFICIAL', 'APPROVED', now()),

  ('Cognitive defusion', 'cognitive-defusion', 'CBT_WORKSHEET',
   'Step back from a sticky worry by noticing the thought as words, not a command.',
   E'## Create a little distance\n\n1. Write the worrying sentence as it sounds in your head.\n2. Read it back starting with: **I notice I am having the thought that...**\n3. Picture the words drifting past like leaves on a stream.\n4. Choose one small, kind next action you can take right now.',
   6, 'INTERMEDIATE', 'OFFICIAL', 'APPROVED', now()),

  ('One-minute gratitude note', 'one-minute-gratitude-note', 'JOURNAL_PROMPT',
   'Notice three small, concrete anchors without forcing positivity.',
   E'## Three small anchors\n\n1. One small sensory detail that felt nice today (warm tea, sunlight, quiet air).\n2. One person, creature, or thing that made today a little easier.\n3. One kind sentence you can offer yourself right now.',
   2, 'BEGINNER', 'OFFICIAL', 'APPROVED', now())
ON CONFLICT (slug) DO NOTHING;

INSERT INTO exercise_tags (exercise_id, tag)
SELECT e.id, t.tag
FROM exercises e
JOIN (VALUES
        ('box-breathing', 'anxiety'),
        ('box-breathing', 'panic'),
        ('box-breathing', 'quick'),
        ('naming-the-thought', 'anxiety'),
        ('naming-the-thought', 'overthinking'),
        ('five-things-around-you', 'panic'),
        ('five-things-around-you', 'quick'),
        ('three-lines-before-bed', 'sleep'),
        ('three-lines-before-bed', 'reflection'),
        ('4-7-8-breathing', 'sleep'),
        ('4-7-8-breathing', 'anxiety'),
        ('physiological-sigh', 'panic'),
        ('physiological-sigh', 'quick'),
        ('coherent-breathing', 'focus'),
        ('coherent-breathing', 'calm'),
        ('progressive-muscle-relaxation', 'tension'),
        ('progressive-muscle-relaxation', 'sleep'),
        ('two-minute-body-scan', 'quick'),
        ('two-minute-body-scan', 'mindfulness'),
        ('three-three-three-anchor', 'panic'),
        ('three-three-three-anchor', 'quick'),
        ('cognitive-defusion', 'overthinking'),
        ('cognitive-defusion', 'anxiety'),
        ('one-minute-gratitude-note', 'reflection'),
        ('one-minute-gratitude-note', 'mood')
     ) AS t(slug, tag) ON t.slug = e.slug
ON CONFLICT (exercise_id, tag) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Subscriptions: everyone starts on Free so plan gating can be tested by
-- upgrading one account.
-- ---------------------------------------------------------------------------
INSERT INTO subscriptions (user_id, plan_id, provider, status)
SELECT u.id, p.id, 'MOCK', 'ACTIVE'
FROM users u
CROSS JOIN plans p
WHERE u.id::text LIKE 'd0000000-0000-4000-a000-%'
  AND p.code = 'FREE'
  AND NOT EXISTS (
    SELECT 1 FROM subscriptions s
    WHERE s.user_id = u.id AND s.status IN ('TRIALING', 'ACTIVE', 'PAST_DUE')
  );

-- Seeded follows so the demo patient's home feed includes the demo posts
-- authored by the psychiatrists and owner.
INSERT INTO follows (follower_user_id, followee_user_id)
VALUES
  ('d0000000-0000-4000-a000-000000000004', 'd0000000-0000-4000-a000-000000000005'),
  ('d0000000-0000-4000-a000-000000000004', 'd0000000-0000-4000-a000-000000000006'),
  ('d0000000-0000-4000-a000-000000000004', 'd0000000-0000-4000-a000-000000000007'),
  ('d0000000-0000-4000-a000-000000000004', 'd0000000-0000-4000-a000-000000000001')
ON CONFLICT (follower_user_id, followee_user_id) DO NOTHING;
