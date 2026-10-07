#!/usr/bin/env python3
"""
Checks that .env.example and the application config agree.

WHY THIS EXISTS

This project has now shipped the same bug four separate times: a string that
existed in one place and not another, with nothing to notice.

  - plan feature keys      the seed said "chatbotMessagesPerDay", the code read
                           "chatbotDailyMessages", so every paying customer
                           would have silently received the FREE tier's limits
  - storage config keys    mindspace.storage.* vs what @Value actually read
  - permission strings     a role was granted a permission that had no row
  - theme names            WARM_SAND in Java, high-contrast in CSS, so the
                           accessibility theme could not be saved and any
                           account already on it browsed with every colour
                           variable resolving to empty

Environment variables are the same shape of problem and the failure is just as
quiet. Two directions, both bad:

  A. A variable in .env.example that nothing reads. Someone sets it, believes
     they have configured something, and has not. This is how you get a
     production deploy with a carefully filled-in value that has no effect.

  B. A variable the application requires that .env.example does not mention.
     The deploy fails at startup with a Spring placeholder error, which is at
     least loud - but it fails after the build, in front of whoever is doing
     the release, on a variable nobody documented.

So: every ${VAR} in the YAML must appear in .env.example, and every variable
in .env.example must appear in the YAML. Exit 1 on either.

Run: python3 scripts/check-env-documented.py
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
RESOURCES = ROOT / 'backend/src/main/resources'
ENV_EXAMPLE = ROOT / '.env.example'
COMPOSE = ROOT / 'docker-compose.yml'

# Note the digits in the character class. An earlier draft of this used
# [A-Z_]+, which silently truncated STORAGE_S3_ENDPOINT to "STORAGE_S" and
# would have reported the S3 settings as undocumented. Getting a character
# class wrong is exactly how the permissions check went blind to
# "content:review:user-uploads" - so it is worth stating why each one is what
# it is: environment variable names here are upper snake case and may contain
# digits.
VAR_PATTERN = re.compile(r'\$\{([A-Z][A-Z0-9_]*)[:}]')

problems = []


def yaml_variables():
    """Every ${VAR} referenced by any Spring profile."""
    found = {}
    for path in sorted(RESOURCES.glob('application*.yml')):
        text = path.read_text()
        # Strip comment lines first. application.yml explains the convention
        # using a literal "${VAR}" in prose, and counting that as a real
        # variable would make this check demand a variable named VAR.
        code = '\n'.join(
            line for line in text.split('\n') if not line.lstrip().startswith('#'))
        for name in VAR_PATTERN.findall(code):
            found.setdefault(name, []).append(path.name)
    return found


def env_example_variables():
    """Every NAME= line in .env.example, ignoring comments and blanks."""
    found = set()
    for line in ENV_EXAMPLE.read_text().split('\n'):
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        match = re.match(r'([A-Z][A-Z0-9_]*)=', line)
        if match:
            found.add(match.group(1))
    return found


def compose_variables():
    """Variables set in docker-compose.yml, so they can be cross-checked too."""
    found = set()
    for line in COMPOSE.read_text().split('\n'):
        stripped = line.strip()
        if stripped.startswith('#'):
            continue
        match = re.match(r'([A-Z][A-Z0-9_]*):\s', stripped)
        if match:
            found.add(match.group(1))
    return found


yaml_vars = yaml_variables()
documented = env_example_variables()
composed = compose_variables()

print(f'{len(yaml_vars)} variables referenced in application*.yml')
print(f'{len(documented)} variables documented in .env.example')
print(f'{len(composed)} variables set in docker-compose.yml')
print()

# ---- Direction A: documented but never read -------------------------------
unread = sorted(documented - set(yaml_vars))
if unread:
    problems.append(
        'documented in .env.example but read by nothing in application*.yml - '
        'either wire it up or delete it, because as it stands someone will set '
        f'it and believe they have configured something: {unread}')
print(f'  [{"ok" if not unread else "FAIL"}] every documented variable is actually read')

# ---- Direction B: read but not documented ---------------------------------
undocumented = sorted(set(yaml_vars) - documented)
if undocumented:
    problems.append(
        'read by application*.yml but missing from .env.example - whoever does '
        f'the next deploy has no way to know these exist: {undocumented}')
print(f'  [{"ok" if not undocumented else "FAIL"}] every variable read is documented')

# ---- docker-compose should not invent names either ------------------------
compose_only = sorted(composed - set(yaml_vars))
# SPRING_PROFILES_ACTIVE is read by Spring Boot itself rather than by our YAML,
# and POSTGRES_*/MINIO_* configure the third-party images, not our application.
expected_external = {
    'SPRING_PROFILES_ACTIVE',
    'POSTGRES_DB', 'POSTGRES_USER', 'POSTGRES_PASSWORD', 'POSTGRES_HOST_AUTH_METHOD',
    'MINIO_ROOT_USER', 'MINIO_ROOT_PASSWORD',
}
compose_only = [name for name in compose_only if name not in expected_external]
if compose_only:
    problems.append(
        'set in docker-compose.yml but read by nothing in application*.yml - a '
        f'compose variable that has no effect: {compose_only}')
print(f'  [{"ok" if not compose_only else "FAIL"}] docker-compose sets no variable that is ignored')

# ---- Anything required in production must be documented as required -------
# A bare ${VAR} in application-prod.yml has no fallback, so a missing value
# stops the deploy. Those are the ones somebody has to fill in, and they need
# to be findable.
prod = (RESOURCES / 'application-prod.yml')
prod_code = '\n'.join(
    line for line in prod.read_text().split('\n') if not line.lstrip().startswith('#'))
required_in_prod = sorted(set(re.findall(r'\$\{([A-Z][A-Z0-9_]*)\}', prod_code)))
example_text = ENV_EXAMPLE.read_text()
required_section = example_text.split('# OPTIONAL.')[0]
missing_from_required = [
    name for name in required_in_prod if f'\n{name}=' not in required_section]
if missing_from_required:
    problems.append(
        'has no default in application-prod.yml, so a missing value fails the '
        'deploy, but is not listed in the REQUIRED section of .env.example: '
        f'{missing_from_required}')
print(f'  [{"ok" if not missing_from_required else "FAIL"}] '
      f'all {len(required_in_prod)} production-required variables are in the required section')

# ---- Profiles that are referenced must actually exist --------------------
#
# This check comes from a real, quiet, security-relevant bug.
#
# application.yml said demo accounts are seeded "by the dev and staging
# profiles only". SecurityConfig said API documentation is exposed in "dev and
# staging only". Both were accurate descriptions of a profile that HAD NO
# CONFIGURATION FILE.
#
# So SPRING_PROFILES_ACTIVE=staging loaded application.yml and nothing else,
# which meant no demo accounts to sign in as, and - the part that matters -
# Swagger UI fully exposed, because the springdoc shutdown lives only in
# application-prod.yml. Someone would have stood up a staging environment,
# believed it was configured, and published a complete machine-readable map of
# every endpoint and parameter.
#
# Same shape as the unused spring-boot-starter-websocket and the /ws/ nginx
# block: a capability that documentation asserts and code does not provide.
# Comments are not checked by anything, so they drift silently and are trusted
# absolutely.
profile_files = {path.stem.replace('application-', '')
                 for path in RESOURCES.glob('application-*.yml')}

# Profile names mentioned in prose in the YAML or in the Java. Restricted to a
# known vocabulary rather than "any word next to the word profile", because a
# loose pattern here produces noise and a noisy check gets ignored.
KNOWN_PROFILE_NAMES = {'dev', 'staging', 'prod', 'test', 'worker'}
mentioned = set()
searched = list(RESOURCES.glob('application*.yml')) + \
    list((ROOT / 'backend/src/main/java').rglob('*.java'))
for path in searched:
    text = path.read_text()
    for name in KNOWN_PROFILE_NAMES:
        # "the dev and staging profiles", "@Profile(\"prod\")", "dev profile"
        if f'{name} profile' in text or f'{name} and ' in text or f'and {name} ' in text \
                or f'"{name}"' in text and 'Profile' in text:
            mentioned.add(name)

# 'test' and 'worker' are special cases, both honest about themselves:
#   test   - there are no JUnit tests yet, so no application-test.yml is needed
#   worker - selected by MindSpaceApplication's javadoc as a future mode; the
#            transcode worker is not built and README.md says so
ignored = {'test', 'worker'}
missing_profiles = sorted((mentioned - profile_files) - ignored)
if missing_profiles:
    problems.append(
        'profiles referred to in configuration or code that have no '
        'application-<profile>.yml, so activating one silently falls back to '
        f'the base config: {missing_profiles}')
print(f'  [{"ok" if not missing_profiles else "FAIL"}] every profile mentioned '
      f'has a config file ({sorted(profile_files)})')

print()
if problems:
    for problem in problems:
        print('FAIL:', problem)
    sys.exit(1)
print('PASS  .env.example matches what the application reads.')
