#!/usr/bin/env python3
"""
Compares the frontend's copies of backend constants against the Java source.

WHY THIS EXISTS
Twice during this build, a name that existed in two places drifted apart and
nothing failed - it just quietly did the wrong thing:

  * The plan seed data used `chatbotMessagesPerDay` while the code read
    `chatbotDailyMessages`. Every paying customer silently got free-tier
    limits. No error, no log line.
  * The YAML config used `mindspace.billing.*` while the code read
    `mindspace.stripe.*`, so payments would have been in mock mode in
    production.

A misspelled permission string in the frontend has the same shape of failure:
`can('moderaton:queue:read')` returns false, the menu item just is not there,
and nobody files a bug for a button they never knew about.

So this compares the lists and exits non-zero on any difference. It runs in CI.

A LESSON THIS SCRIPT LEARNED THE HARD WAY
It used to compare exactly two lists, Java and TypeScript, using the pattern
`[a-z_]+:[a-z_:]+` on both. When `content:review:user-uploads` was added, the
hyphen fell outside that character class, so the permission matched in
NEITHER file. Both sides came back 46, the sets were identical, and the check
printed "No contract drift found" while being blind to the newest entry.

Two lists parsed with the same wrong assumption will always agree. So
permissions are now checked in four places - the Java constants, the
TypeScript constants, the V21 seed rows and the R__ grant lists - each read
with a pattern shaped by that file's own syntax. A regex that misses an entry
in one place now produces a mismatch instead of a false pass.

The grant check also catches a different bug outright: a role granted a
permission string that does not exist in the seed table. SQL will not
complain - the INSERT..SELECT just matches no row - so the role silently
receives nothing.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
BACKEND = ROOT / 'backend/src/main/java/com/mindspace'
FRONTEND = ROOT / 'frontend/src'

problems = []


def compare(label, backend_values, frontend_values):
    missing = sorted(backend_values - frontend_values)
    invented = sorted(frontend_values - backend_values)
    if missing:
        problems.append(f'{label}: in the backend but not the frontend: {missing}')
    if invented:
        problems.append(f'{label}: in the frontend but not the backend: {invented}')
    status = 'ok' if not (missing or invented) else 'MISMATCH'
    print(f'  [{status}] {label}: {len(backend_values)} backend, '
          f'{len(frontend_values)} frontend')


def read(path):
    return path.read_text() if path.exists() else ''


print('Checking frontend constants against the Java source:')

# ---- Permissions --------------------------------------------------------
# The character class allows hyphens. It did not, once, and that was the whole
# problem - see the note at the top of this file.
PERMISSION_BODY = r'[a-z][a-z_:-]*:[a-z_:-]+'

MIGRATIONS = ROOT / 'backend/src/main/resources/db/migration'

java_permissions = set(re.findall(
    r'"(' + PERMISSION_BODY + r')"',
    read(BACKEND / 'security/Permissions.java')))

frontend_permissions = set(re.findall(
    r"'(" + PERMISSION_BODY + r")'",
    read(FRONTEND / 'lib/permissions.ts')))

# The seed table: rows of ('code', 'description') in the permissions INSERT.
seed_text = read(MIGRATIONS / 'V21__reference_roles_permissions_plans.sql')
seeded_permissions = set(re.findall(
    r"\('(" + PERMISSION_BODY + r")',\s*'",
    seed_text))

# The grant lists: every permission string mentioned in the role grants.
grant_text = read(MIGRATIONS / 'R__role_permission_grants.sql')
granted_permissions = set(re.findall(
    r"'(" + PERMISSION_BODY + r")'",
    grant_text))

compare('permissions (java vs frontend)', java_permissions, frontend_permissions)
compare('permissions (java vs seed rows)', java_permissions, seeded_permissions)

# Grants are a subset, not an equal set: not every permission has to be given
# to a role, and SUPER_ADMIN is granted by exclusion so its list names only
# the permissions it is denied. So this checks one direction only - every
# granted string must exist as a seeded permission.
granted_but_never_defined = sorted(granted_permissions - seeded_permissions)
if granted_but_never_defined:
    problems.append(
        'role grants reference permissions that no seed row creates, so the '
        f'grant silently does nothing: {granted_but_never_defined}')
    print(f'  [MISMATCH] permissions (grants exist): '
          f'{len(granted_but_never_defined)} granted but never defined')
else:
    print(f'  [ok] permissions (grants exist): all '
          f'{len(granted_permissions)} granted strings are real')

# ---- Theme names --------------------------------------------------------
# Checked in FOUR places, because this one drifted in all of them at once and
# the failure was almost invisible.
#
# The names live in: the Java enum, the SQL CHECK constraint, the TypeScript
# union, and the [data-theme="..."] blocks in the CSS. An entry missing from
# the CSS does not fall back to a default - every colour custom property
# resolves to empty, so the page renders with browser-default black text and
# no surfaces, borders or accents. Against a white background that reads as
# "roughly the light theme" rather than as broken.
#
# What actually happened: the enum and the constraint said WARM_SAND, the
# TypeScript and the CSS said high-contrast. So the accessibility theme could
# not be saved, and anybody stored as WARM_SAND browsed with no palette.
THEME_MIGRATIONS = ROOT / 'backend/src/main/resources/db/migration'

java_themes = set(re.findall(
    r'^\s{4}(LIGHT|DARK|[A-Z]+_[A-Z]+)(?:,|$)',
    read(BACKEND / 'users/ThemePreference.java'),
    re.MULTILINE))

# Read only the ThemeName union itself, stopping at its terminating
# semicolon. An earlier version took a fixed 400-character window and
# swallowed the start of the next type, which made AppointmentStatus's
# NO_SHOW look like a sixth theme.
types_source = read(FRONTEND / 'lib/types.ts')
theme_union_start = types_source.find('export type ThemeName')
theme_union = types_source[
    theme_union_start:types_source.find(';', theme_union_start)]
frontend_themes = set(re.findall(r"'(\w+)'", theme_union))

# The CHECK constraint, taken from the LAST migration that defines it - the
# original in V2 was corrected forward by a later one, and reading the older
# text would report the bug this check was written to prevent.
#
# Sorted by version NUMBER, the way Flyway orders them. A plain filename sort
# puts V22 before V2__users because '2' sorts before '_', so this check read
# the superseded constraint and reported a mismatch that did not exist.
def migration_version(path):
    return int(re.match(r'V(\d+)__', path.name).group(1))


constraint_themes = set()
for path in sorted(THEME_MIGRATIONS.glob('V*.sql'), key=migration_version):
    found = re.search(r'user_settings_theme_valid CHECK \(\s*theme IN \(([^)]*)\)',
                      read(path))
    if found:
        constraint_themes = set(re.findall(r"'(\w+)'", found.group(1)))

# The CSS blocks, converted back to enum spelling: high-contrast -> HIGH_CONTRAST
css_themes = {
    name.upper().replace('-', '_')
    for name in re.findall(r"\[data-theme='([a-z-]+)'\]",
                           read(FRONTEND / 'styles/themes.css'))
}

compare('theme names (java vs frontend)', java_themes, frontend_themes)
compare('theme names (java vs sql constraint)', java_themes, constraint_themes)
compare('theme names (java vs css blocks)', java_themes, css_themes)

# ---- Role codes ---------------------------------------------------------
compare(
    'role codes',
    set(re.findall(r'"(USER|PSYCHIATRIST_PENDING|PSYCHIATRIST_VERIFIED|MODERATOR|SUPER_ADMIN)"',
                   read(BACKEND / 'security/RoleCodes.java'))),
    set(re.findall(r"\| '(USER|PSYCHIATRIST_PENDING|PSYCHIATRIST_VERIFIED|MODERATOR|SUPER_ADMIN)'",
                   read(FRONTEND / 'lib/types.ts'))))

# ---- Moderation targets: the whitelist that keeps moderation away from
#      clinical data. A drift here is a privacy problem, not a cosmetic one.
compare(
    'moderation target types',
    set(re.findall(r'"(POST|COMMENT|CONTENT_ITEM|USER)"',
                   read(BACKEND / 'moderation/ModerationTargets.java'))),
    set(re.findall(r"'(POST|COMMENT|CONTENT_ITEM|USER)'",
                   read(FRONTEND / 'lib/types.ts'))))

# ---- Plan feature keys --------------------------------------------------
# The exact bug from the list above. PlanFeatures.KNOWN_KEYS is the authority;
# the migration that seeds them must not use any other name.
known_keys = set(re.findall(r'String (?:[A-Z_]+) = "(\w+)"',
                            read(BACKEND / 'billing/PlanFeatures.java')))
seeded_keys = set()
migrations = ROOT / 'backend/src/main/resources/db/migration'
for migration in sorted(migrations.glob('*.sql')):
    text = migration.read_text()
    if 'INSERT INTO plans' not in text:
        continue
    # Keys as they appear inside the seeded jsonb literal. Anchored on the
    # jsonb cast so that ordinary SQL strings are not mistaken for keys.
    for blob in re.findall(r"'(\{.*?\})'::jsonb", text, re.DOTALL):
        seeded_keys |= set(re.findall(r'"(\w+)"\s*:', blob))
if not known_keys:
    problems.append('plan features: could not read KNOWN_KEYS from PlanFeatures.java')
if not seeded_keys:
    problems.append('plan features: found no seeded keys - this check is not working')
if known_keys and seeded_keys:
    unknown = sorted(seeded_keys - known_keys)
    if unknown:
        problems.append(
            f'plan features: seeded in SQL but unknown to PlanFeatures.java: {unknown}')
    print(f'  [{"ok" if not unknown else "MISMATCH"}] plan feature keys: '
          f'{len(known_keys)} known, {len(seeded_keys)} seeded')

# ---- Untyped request bodies --------------------------------------------
#
# This check exists because of a bug that cost nothing to write and would have
# been very expensive to find.
#
# endpoints.ts used to build request bodies as inline object literals:
#
#     body: { accepting },          // server reads "acceptingNewPatients"
#     body: { attended },           // server reads "patientAttended"
#
# `body` was typed `unknown`, so TypeScript checked nothing. The server saw a
# field it did not recognise, ignored it, defaulted the real field to false,
# and answered 200. Result: "accepting new patients" always turned the
# practitioner's books OFF, and marking a session attended always recorded a
# NO-SHOW on the patient's record. Two silent, damaging, invisible bugs.
#
# The fix was to declare each body against the generated request type:
#
#     const body: SetAcceptingRequest = { acceptingNewPatients };
#
# which makes the key names a compile error rather than a runtime shrug. This
# check keeps it that way, because writing the literal inline is the shorter,
# more natural thing to do and someone will reach for it again.
endpoints_source = read(FRONTEND / 'lib/endpoints.ts')

# Two ways to build a body without a type, and the check has to catch BOTH.
# It originally caught only the first, which meant it reported success on
#     const body = { accepting: acceptingNewPatients };
# - unannotated, so still completely unchecked by TypeScript. That is the same
# mistake as the permissions regex that disallowed hyphens: a checker with one
# blind spot prints "ok" and is worse than no checker, because it is believed.
untyped = []

#   1. an inline literal passed straight to request():  body: { foo },
untyped += [line.strip() for line in
            re.findall(r'^.*\bbody:\s*\{.*$', endpoints_source, re.MULTILINE)]

#   2. a local with no type annotation:  const body = { foo };
#      The annotated form is `const body: SomeRequest = {`, so the absence of a
#      colon before the = is exactly what makes it unchecked.
untyped += [line.strip() for line in
            re.findall(r'^.*\bconst\s+body\s*=.*$', endpoints_source, re.MULTILINE)]

if untyped:
    problems.append(
        'request bodies in endpoints.ts that TypeScript cannot check - declare a local '
        'against the generated request type, as `const body: SomeRequest = {...}`, so '
        f'the key names are verified against the Java record: {untyped}')
print(f'  [{"ok" if not untyped else "MISMATCH"}] request bodies: '
      f'{len(untyped)} unchecked (want 0)')

# Every `const body: SomeRequest` must name a type that really is in the
# generated types.ts, so nobody can satisfy the check above by hand-writing a
# request interface. A hand-written one would put us back to two lists that
# agree only by luck, which is how the plan feature keys, the config keys, the
# permission strings and the theme names all went wrong.
declared = set(re.findall(r'const body:\s*(\w+)\s*=', endpoints_source))
generated = set(re.findall(r'export interface (\w+)', read(FRONTEND / 'lib/types.ts')))
hand_written = sorted(declared - generated)
if hand_written:
    problems.append(f'request body types not present in generated types.ts: {hand_written}')
print(f'  [{"ok" if not hand_written else "MISMATCH"}] request body types: '
      f'{len(declared)} declared, {len(hand_written)} not generated')

print()
if problems:
    for problem in problems:
        print('FAIL:', problem)
    sys.exit(1)
print('No contract drift found.')
