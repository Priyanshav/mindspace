-- V24: Seed MindSpace's official curated mental health exercises in every environment.
--
-- Demo accounts and sample social content remain strictly inside db/demo (dev and
-- staging only). Official platform exercises contain no user accounts or secrets and
-- belong in the main library in production as well. Written with ON CONFLICT DO NOTHING
-- so dev/staging demo seeding remains completely idempotent.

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
