#!/usr/bin/env bash
# =============================================================================
# Runs the payment webhook security checks against a real, running backend.
#
#   ./scripts/check-webhook-security.sh
#
# WHY THIS WRAPPER EXISTS, rather than just calling the Python script:
#
# verify-webhook-security.py sends forged and correctly-signed webhooks and
# asserts what comes back. That only tests anything if the backend has a Stripe
# webhook secret configured. Without one, BillingConfiguration builds the MOCK
# provider and the endpoint answers 503 "billing not configured" to
# EVERYTHING - forged and genuine alike - so all 13 checks fail for a reason
# that has nothing to do with security.
#
# That is not hypothetical. The CI pipeline was written to call the Python
# script directly against the main dev instance, which runs in mock mode, and
# it would have failed on every run - the "does a forged webhook get rejected?"
# check reporting red because payments were switched off. A check that is red
# for the wrong reason gets marked as expected-to-fail, and then it is not a
# check any more.
#
# So this script starts a SEPARATE backend instance with well-formed but fake
# Stripe keys, on its own port, runs the checks against that, and shuts it
# down. The main instance stays in mock mode, which is what the rest of the
# test suite expects.
#
# The keys are obviously fake and are never used to talk to Stripe: signature
# verification is entirely local HMAC, so a fake secret exercises exactly the
# code path a real one would.
# =============================================================================
set -u

cd "$(dirname "$0")/.."

# Windows ships a Microsoft Store stub named python3.exe that fails when run.
if ! python3 -c "import sys" >/dev/null 2>&1; then
    if command -v python >/dev/null 2>&1 && python -c "import sys" >/dev/null 2>&1; then
        python3() { command python "$@"; }
        export -f python3 2>/dev/null || true
    fi
fi

PORT=${WEBHOOK_TEST_PORT:-8098}
SECRET="whsec_0000000000000000000000000000000000000000"
LOG=$(mktemp)

# A jar if one has been built, otherwise Maven. CI downloads the jar as an
# artifact; a developer running this locally has probably not packaged.
JAR=$(ls backend/target/mindspace-backend-*.jar 2>/dev/null | head -1)

echo "Starting a backend on port $PORT with a webhook secret configured"

start_env() {
  export SPRING_PROFILES_ACTIVE=${SPRING_PROFILES_ACTIVE:-dev}
  export PORT="$PORT"
  export SERVER_PORT="$PORT"
  # Well-formed and fake. BillingConfiguration requires both to be present
  # together, and refuses to start with only one - a secret key without a
  # webhook secret means checkout works and the platform never learns whether
  # anybody paid.
  export STRIPE_SECRET_KEY="sk_test_00000000000000000000000000"
  export STRIPE_WEBHOOK_SECRET="$SECRET"
}

if [ -n "$JAR" ]; then
    start_env
    java -jar "$JAR" > "$LOG" 2>&1 &
else
    echo "(no packaged jar found, using mvn spring-boot:run)"
    ( cd backend && start_env && exec mvn -B -q spring-boot:run ) > "$LOG" 2>&1 &
fi
APP_PID=$!

# Always stop the instance we started, however this script exits - including
# when a check fails. Leaving a stray backend holding port 8098 makes the next
# run fail with a confusing "port already in use".
cleanup() {
    kill "$APP_PID" 2>/dev/null
    wait "$APP_PID" 2>/dev/null
}
trap cleanup EXIT

echo -n "waiting for it to answer"
for attempt in $(seq 1 60); do
    if curl --fail --silent --max-time 2 "http://127.0.0.1:$PORT/health" > /dev/null 2>&1; then
        echo " up after ${attempt}s"
        break
    fi
    if ! kill -0 "$APP_PID" 2>/dev/null; then
        echo
        echo "FAIL: the backend exited while starting up"
        tail -30 "$LOG"
        exit 1
    fi
    echo -n "."
    sleep 1
done

if ! curl --fail --silent --max-time 2 "http://127.0.0.1:$PORT/health" > /dev/null 2>&1; then
    echo
    echo "FAIL: the backend did not start within 60 seconds"
    tail -30 "$LOG"
    exit 1
fi

# Confirm it really is in live mode. If this instance were also in mock mode
# the checks below would fail for the wrong reason, which is the whole problem
# this script exists to avoid - so it is worth asserting rather than assuming.
if grep -q "MockPaymentProvider" "$LOG"; then
    echo "FAIL: this instance is in MOCK payment mode, so the webhook checks"
    echo "      would be testing nothing. The Stripe environment variables did"
    echo "      not reach the application."
    exit 1
fi

echo
python3 scripts/verify-webhook-security.py --api "http://127.0.0.1:$PORT" --secret "$SECRET"
RESULT=$?

if [ $RESULT -ne 0 ]; then
    echo
    echo "--- backend log, last 30 lines ---"
    tail -30 "$LOG"
fi

exit $RESULT
