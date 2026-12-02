#!/usr/bin/env bash
# =============================================================================
# The MindSpace API test suite
#
#   ./scripts/api-tests/run-all.sh
#
# Signs in as each demo account and exercises the API the way the app does.
# Prints what it observed rather than only pass/fail, because most of the value
# here is being able to read what the platform actually did - "score 9
# rejected -> VALIDATION_FAILED" is more useful than a green tick.
#
# BE HONEST ABOUT WHAT THIS IS. This is not a unit test suite. There are no
# JUnit tests in this repository (backend/src/test is empty). The verification
# that exists is:
#
#   - these scripts, against a real running stack and a real Postgres
#   - the browser checks in scripts/browser, which open all 26 screens as all
#     five roles and fail on any console error or 4xx
#   - the static checks in scripts/*.py, which compare every list of constants
#     against every other place it is written down
#
# That combination caught every bug listed in README.md, and several of them -
# the forged webhook returning 200, the theme that blanked the palette, the
# request-body key mismatch that recorded a no-show for a patient who attended
# - would not have been caught by unit tests of the individual classes,
# because each class was behaving exactly as written.
#
# ONE THING TO KNOW ABOUT THESE SCRIPTS, learned the hard way. They started
# out as pure `echo` - they printed what the API returned and trusted a human
# to notice a wrong answer. Not one of them contained an `exit 1`, so this
# runner's check for a non-zero exit could never fire, and it reported
# success on every run by construction. The header you are reading used to
# claim they "assert loudly on the things that matter (a forged webhook must
# not return 200)"; that check was an echo like all the others.
#
# The facts that must hold now go through scripts/api-tests/assert.sh, which
# counts them and exits non-zero. Each suite ends with a "=== The facts that
# must hold ===" section and a call to finish. When you add a check, decide
# which kind it is: a print if you want to see the shape of a response, an
# expect_* if a wrong answer means the build is broken.
#
# What it does NOT give you is fast feedback on a single function, or a
# regression net that runs without a database. Real JUnit tests belong on the
# roadmap; see the "Not built yet" section of README.md.
#
# REQUIREMENTS
#   - the backend running with the dev profile, so the demo accounts exist
#   - psql on PATH, for the handful of assertions that check what is actually
#     stored (that chat messages are ciphertext at rest, for instance, which
#     you cannot see through the API by design)
#
# CONFIGURATION (defaults match docker-compose.yml)
#   API_BASE_URL   http://127.0.0.1:8080
#   PGHOST PGPORT PGUSER PGDATABASE PGPASSWORD
# =============================================================================
set -u

# Not `set -e`. These scripts deliberately make requests that are meant to
# fail - a forged webhook, a mood score of 9, a moderator reaching for a
# clinical note - and print the rejection. Exiting on the first non-zero curl
# would stop the suite at the first thing it is testing.
cd "$(dirname "$0")"

# Windows ships a Microsoft Store stub named python3.exe that fails when run.
if ! python3 -c "import sys" >/dev/null 2>&1; then
    if command -v python >/dev/null 2>&1 && python -c "import sys" >/dev/null 2>&1; then
        python3() { command python "$@"; }
        export -f python3 2>/dev/null || true
    fi
fi

# When PG* variables are not provided by the caller (e.g. CI or Docker),
# populate defaults from the repository root .env if present.
if [ -f "../../.env" ] && [ -z "${PGHOST:-}" ] && [ -z "${PGPORT:-}" ] && [ -z "${PGUSER:-}" ] && [ -z "${PGDATABASE:-}" ]; then
    eval "$(python3 - <<'PY'
import pathlib, re, shlex
env = {}
for raw in pathlib.Path('../../.env').read_text(encoding='utf-8').splitlines():
    line = raw.strip()
    if not line or line.startswith('#') or '=' not in line:
        continue
    k, v = line.split('=', 1)
    env[k.strip()] = v.strip().strip('"').strip("'")
m = re.match(r'^jdbc:postgresql://([^:/]+)(?::(\d+))?/([^?]+)', env.get('DATABASE_URL', ''))
if m:
    print(f"export PGHOST={shlex.quote(m.group(1))}")
    print(f"export PGPORT={shlex.quote(m.group(2) or '5432')}")
    print(f"export PGDATABASE={shlex.quote(m.group(3))}")
if 'DATABASE_USER' in env:
    print(f"export PGUSER={shlex.quote(env['DATABASE_USER'])}")
if 'DATABASE_PASSWORD' in env:
    print(f"export PGPASSWORD={shlex.quote(env['DATABASE_PASSWORD'])}")
PY
)"
fi

API=${API_BASE_URL:-http://127.0.0.1:8080}

echo "Checking the API is up at $API"
if ! curl --fail --silent "$API/health" > /dev/null; then
    echo "FAIL: nothing is answering at $API/health"
    echo "      Start the backend with the dev profile first:"
    echo "        docker compose up backend"
    echo "      or:"
    echo "        cd backend && SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run"
    exit 1
fi

if ! command -v psql > /dev/null; then
    echo "FAIL: psql is not on PATH. Some checks read the database directly,"
    echo "      because 'the ciphertext is not the plaintext' cannot be"
    echo "      verified through an API that decrypts on the way out."
    exit 1
fi

# Being on PATH is not the same as being able to connect, and this check used
# to stop at the former. When psql was present but pointed at the wrong port,
# every direct-database assertion failed quietly. One of those assertions is
# the line in auth.sh that clears the deliberate lockout before the remaining
# suites run - so the demo patient stayed locked, every later sign-in returned
# 401, and the suites filled with Python KeyErrors while still exiting 0.
#
# run-all.sh then printed "All suites ran." A misconfigured database turned the
# whole suite into noise and still reported success. So connect for real, and
# print the settings being used, because "which database did it actually talk
# to?" is the first question when output looks wrong.
PSQL_TARGET="${PGUSER:-$(id -un)}@${PGHOST:-local socket}:${PGPORT:-5432}/${PGDATABASE:-$(id -un)}"
if ! psql -tAc 'SELECT 1' > /dev/null 2>&1; then
    echo "FAIL: psql is installed but cannot connect to $PSQL_TARGET"
    echo
    echo "      Several assertions read the database directly, and one of them"
    echo "      resets the account lockout that the auth suite creates on"
    echo "      purpose. If those silently fail, everything after them fails"
    echo "      for a reason that has nothing to do with the code."
    echo
    echo "      Point the standard libpq variables at your database, e.g.:"
    echo "        export PGHOST=127.0.0.1 PGPORT=5432 \\"
    echo "               PGUSER=mindspace PGDATABASE=mindspace_app \\"
    echo "               PGPASSWORD=mindspace"
    exit 1
fi
echo "Database reachable at $PSQL_TARGET"

# Order matters a little: auth first, because if sign-in is broken every other
# script fails in a way that does not explain itself.
SUITES="auth mood social appointments platform"

failed=""
for suite in $SUITES; do
    echo
    echo "############################################################"
    echo "# $suite"
    echo "############################################################"
    if bash "$suite.sh"; then
        echo "--- $suite finished ---"
    else
        echo "--- $suite EXITED NON-ZERO ---"
        failed="$failed $suite"
    fi
done

echo
echo "############################################################"
if [ -n "$failed" ]; then
    echo "# FAILED:$failed"
    exit 1
fi
echo "# All suites passed."
echo "#"
echo "# Each suite ends with a count of its assertions. Those are the lines"
echo "# that can fail the run; everything else is a print, there so the shape"
echo "# of a response is visible when something does break."
echo "#"
echo "# This distinction used to not exist. Every check was a print, no suite"
echo "# contained a single exit 1, and so the failure branch above was dead"
echo "# code: the runner said \"All suites ran\" no matter what the API did."
echo "############################################################"
