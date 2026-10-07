import json, re, sys, textwrap

import pathlib

# Same reasoning as parse-java-dtos.py: located from this file, not from an
# absolute path, so CI and a local checkout both work.
ROOT = pathlib.Path(__file__).resolve().parent.parent
BUILD = ROOT / 'scripts/build'
RECORDS_JSON = BUILD / 'records.json'
OPENAPI_JSON = BUILD / 'openapi.json'


def die(message):
    """Stop with an explanation instead of a traceback.

    A traceback tells you which line failed. It does not tell you what to do
    about it, and in CI logs it reads like a broken script rather than a
    missing prerequisite. Both exits below say what is missing and give the
    exact command that produces it.
    """
    print(message.strip(), file=sys.stderr)
    sys.exit(1)


if not RECORDS_JSON.exists():
    die(f"""
ERROR: {RECORDS_JSON.name} is missing, so there is nothing to emit.

It is written by the parser that reads the Java records. Run that first:

    python3 scripts/parse-java-dtos.py
""")

records = json.load(open(RECORDS_JSON))

# WHY THIS SCRIPT NEEDS THE RUNNING API AND THE PARSER DOES NOT
#
# parse-java-dtos.py treats openapi.json as an optional cross-check. It has
# already read every record off disk; the spec only tells it whether it
# missed one. Skipping that check loses a warning, not correctness. So that
# script prints a note and carries on.
#
# This script is different. It uses the spec to decide *which* records become
# exported interfaces. Several records are internal - request bodies for
# provider callbacks, wrappers no controller returns - and emitting them
# would publish types the frontend must never depend on. Without the spec
# there is no way to tell an internal record from a public one.
#
# So here it is a hard requirement, and it fails loudly on purpose. The
# tempting alternative - emit everything when the spec is absent - is exactly
# the pattern behind the worst bugs in this project: a plausible-looking
# fallback that quietly produces the wrong output. A types.ts with five extra
# interfaces is not a smaller problem than no types.ts, because nobody
# notices it and the frontend starts importing them.
if not OPENAPI_JSON.exists():
    die(f"""
ERROR: {OPENAPI_JSON.name} is missing.

This script needs the live API surface to know which records are public, so
it cannot run against the source tree alone. Start the backend and capture
its OpenAPI document first:

    # terminal 1
    cd backend && SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run

    # terminal 2, once /health answers
    mkdir -p scripts/build
    curl --fail --silent localhost:8080/v3/api-docs > {OPENAPI_JSON}
    python3 scripts/parse-java-dtos.py
    python3 scripts/emit-types.py

If you only wanted to check that the Java records parse cleanly, run
parse-java-dtos.py on its own - it does not need the API.
""")

spec = json.load(open(OPENAPI_JSON))
used = set(spec['components']['schemas']) | {'ApiErrorResponse'}

# Group the interfaces by the backend package they came from, so the file reads
# feature by feature instead of alphabetically.
GROUPS = [
    ('Authentication and accounts', ('auth/', 'users/')),
    ('Mood tracking',               ('mood/',)),
    ('Social feed',                 ('social/',)),
    ('Psychiatrists',               ('psychiatrists/',)),
    ('Appointments',                ('appointments/',)),
    ('Exercises',                   ('exercises/',)),
    ('Assistant chat',              ('chat/',)),
    ('Crisis support',              ('support/',)),
    ('Media uploads',               ('media/',)),
    ('Content library',             ('content/',)),
    ('Billing and plans',           ('billing/',)),
    ('Notifications',               ('notifications/',)),
    ('Moderation and safety',       ('moderation/',)),
    ('Errors',                      ('common/',)),
]

# Fields the backend declares as String but which only ever hold one of a
# known set of values. Narrowing them here is what makes a mistyped status a
# compile error in the components. Keyed by "Interface.field", or "*.field"
# where the same name means the same thing everywhere.
NARROW = {
    '*.theme': 'ThemeName',
    '*.roles': 'RoleCode[]',
    # NOT '*.kind': the word means different things in different DTOs.
    # ExerciseResponse.kind is BREATHING/CBT_WORKSHEET/..., which is nothing
    # to do with MediaKind. A blanket rule here narrowed it to the wrong
    # union and TypeScript accepted it, because both are just strings at
    # runtime - the sort of mistake that only shows up as a filter that
    # silently matches nothing.
    'MediaAssetResponse.kind': 'MediaKind',
    'ContentItemResponse.kind': 'MediaKind',
    'ExerciseResponse.kind': 'ExerciseKind',
    'AppointmentResponse.status': 'AppointmentStatus',
    'ContentItemResponse.moderationStatus': 'ModerationStatus',
    'ApplicationReviewResponse.verificationStatus': 'ModerationStatus',
    'ModerationQueueItem.targetType': 'ModerationTargetType',
    'ApplyModerationActionRequest.targetType': 'ModerationTargetType',
    'SafetyEventResponse.severity': 'CrisisSeverity',
    'MoodEntryResponse.score': 'MoodScore',
    'LogMoodRequest.score': 'MoodScore',
    'WeeklyMoodDay.score': 'MoodScore',
    'PlaylistResponse.visibility': "'PRIVATE' | 'PUBLIC'",
    'CreatePlaylistRequest.visibility': "'PRIVATE' | 'PUBLIC' | 'private' | 'public'",
    '*.role': "'USER' | 'ASSISTANT'",
    'PostResponse.visibility': 'PostVisibility',
    'CreatePostRequest.visibility': 'PostVisibility',
    'ModerationActionResponse.targetType': 'ModerationTargetType',
    'SubscriptionResponse.status': 'SubscriptionStatus',
    'ModerationQueueItem.score': 'number',
}


def narrow(interface_name, field, ts_type):
    """Swaps a loose `string`/`number` for a union where we know the values."""
    override = NARROW.get(f'{interface_name}.{field}') or NARROW.get(f'*.{field}')
    if not override:
        return ts_type
    # Keep the array-ness the generator worked out from the Java type.
    if ts_type.endswith('[]') and not override.endswith('[]'):
        return f'{override}[]'
    return override


def wrap_comment(text, indent='', width=74):
    body = re.sub(r'\s+', ' ', text).strip()
    if not body:
        return []
    lines = textwrap.wrap(body, width=width - len(indent))
    if len(lines) == 1:
        return [f'{indent}/** {lines[0]} */']
    out = [f'{indent}/**']
    out += [f'{indent} * {ln}' for ln in lines]
    out.append(f'{indent} */')
    return out

header = '''/**
 * The shapes the API sends and receives.
 *
 * GENERATED, then committed. `npm run generate:types` rebuilds this file from
 * the backend's Java DTO records - see scripts/generate-types.py. It is checked
 * in rather than built on the fly so that the frontend compiles without a
 * running backend, and so that a change to the API contract shows up as a
 * reviewable diff instead of a surprise.
 *
 * WHY THE NULLS ARE WHERE THEY ARE
 * A Java record says exactly which fields can be absent. `int` and `boolean`
 * can never be null; `Integer` and `Boolean` are boxed precisely because they
 * can be. Lists are always sent, though they may be empty. That is why some
 * fields below are `| null` and most are not, and it is why this is generated
 * from Java rather than from the OpenAPI document, where springdoc marks almost
 * nothing as required and every field would end up nullable.
 *
 * Dates and UUIDs are `string`. They arrive as JSON strings - ISO-8601 for
 * instants, YYYY-MM-DD for dates - and converting them to Date objects at the
 * edge would mean converting them back for every request. lib/dates.ts has the
 * few helpers that need to do real date work.
 */

/* eslint-disable @typescript-eslint/no-explicit-any */
'''

# Hand-written unions that Java sends as plain Strings. Listing them here means
# a typo in a status string is a compile error instead of a silent no-op.
handwritten = '''
/* ==========================================================================
   Values the backend sends as plain strings

   These arrive as `String` on the Java side, so the generator cannot infer
   them. They are written out by hand so that a mistyped status is a compile
   error rather than a condition that is quietly never true.

   Each list matches a constants class in the backend; the comment says which,
   because that is the file to check when one of these changes.
   ========================================================================== */

/** Matches com.mindspace.security.RoleCodes. */
export type RoleCode =
  | 'USER'
  | 'PSYCHIATRIST_PENDING'
  | 'PSYCHIATRIST_VERIFIED'
  | 'MODERATOR'
  | 'SUPER_ADMIN';

/** Matches the theme_preference enum in the users table. */
export type ThemeName =
  | 'LIGHT'
  | 'DARK'
  | 'TEAL_CALM'
  | 'LAVENDER_DUSK'
  | 'WARM_SAND'
  | 'HIGH_CONTRAST';

/** Matches com.mindspace.appointments.AppointmentStatus. */
export type AppointmentStatus =
  | 'REQUESTED'
  | 'CONFIRMED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'COMPLETED'
  | 'NO_SHOW';

/** Matches com.mindspace.media.MediaKind. */
export type MediaKind = 'IMAGE' | 'AUDIO' | 'VIDEO' | 'DOCUMENT';

/**
 * Matches the kinds listed in Exercise.java.
 *
 * Note this is NOT MediaKind, despite both fields being called `kind`. They
 * were briefly conflated by an over-eager narrowing rule in the generator.
 */
export type ExerciseKind =
  | 'BREATHING'
  | 'CBT_WORKSHEET'
  | 'JOURNAL_PROMPT'
  | 'GUIDED_MEDITATION'
  | 'GROUNDING';

/** Content and practitioner applications share this vocabulary. */
export type ModerationStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

/** Matches com.mindspace.moderation.ModerationTargets - the whitelist. */
export type ModerationTargetType = 'POST' | 'COMMENT' | 'CONTENT_ITEM' | 'USER';

/** Matches com.mindspace.common.safety.CrisisLevel. */
export type CrisisSeverity = 'LOW' | 'MEDIUM' | 'HIGH';

/** Matches com.mindspace.social.PostVisibility. */
export type PostVisibility = 'PUBLIC' | 'FOLLOWERS' | 'PRIVATE';

/**
 * Matches Subscription.LIVE_STATUSES plus the terminal ones.
 *
 * Note that PAST_DUE still grants access. Stripe retries a failed card for
 * about a fortnight and most failures are an expired card, so this is a
 * deliberate product decision, not an oversight - see Subscription.java.
 */
export type SubscriptionStatus =
  | 'TRIALING'
  | 'ACTIVE'
  | 'PAST_DUE'
  | 'CANCELED'
  | 'INCOMPLETE';

/**
 * Mood scores are 1 to 5, lowest to highest.
 *
 * Narrowed to a union rather than left as `number` so that an off-by-one -
 * a 0 or a 6 - cannot reach the mood graph, where it would render off the
 * top of the chart or with no colour at all.
 */
export type MoodScore = 1 | 2 | 3 | 4 | 5;
'''

chunks = [header, handwritten]
emitted = set()

for title, prefixes in GROUPS:
    names = sorted(
        name for name, rec in records.items()
        if name in used and name not in emitted
        and any(rec['path'].startswith(p) for p in prefixes))
    if not names:
        continue
    bar = '=' * 74
    chunks.append(f'/* {bar}\n   {title}\n   {bar} */\n')
    for name in names:
        emitted.add(name)
        rec = records[name]
        lines = []
        if rec['summary']:
            lines += wrap_comment(rec['summary'])
        lines.append(f'export interface {name} {{')
        for field, ts, nullable, desc, _java in rec['fields']:
            ts = narrow(name, field, ts)
            if desc:
                lines += wrap_comment(desc, indent='  ')
            lines.append(f'  {field}: {ts}{" | null" if nullable else ""};')
        lines.append('}')
        chunks.append('\n'.join(lines) + '\n')

leftover = sorted(n for n in used if n not in emitted and n in records)
if leftover:
    chunks.append('/* Ungrouped */\n')
    for name in leftover:
        rec = records[name]
        lines = [f'export interface {name} {{']
        for field, ts, nullable, desc, _java in rec['fields']:
            lines.append(f'  {field}: {ts}{" | null" if nullable else ""};')
        lines.append('}')
        chunks.append('\n'.join(lines) + '\n')

open(ROOT / 'frontend/src/lib/types.ts', 'w').write('\n'.join(chunks))
print('wrote types.ts,', len(emitted) + len(leftover), 'interfaces')
