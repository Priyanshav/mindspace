# The missing half of these test scripts.
#
# WHY THIS FILE EXISTS
#
# Every check in these suites used to be an `echo`. They printed what the API
# did and left it to a human to notice when the answer was wrong. That reads
# fine and it is completely hollow: not one of the five suites contained a
# single `exit 1`, so run-all.sh's "did the suite exit non-zero?" test could
# never fire for any suite, ever. The runner would print "All suites ran."
# with the API comprehensively broken, and its own header claimed the scripts
# "assert loudly on the things that matter (a forged webhook must not return
# 200)" - which was exactly the check that only printed.
#
# A printed alarm is not an assertion. Nobody reads 400 lines of passing
# output looking for the one line that changed.
#
# So: the informative prints stay, because seeing the actual shape of a
# response is genuinely useful when something breaks. But every fact that
# MUST hold - a forged signature must not be accepted, an admin must not be
# able to read mood data - now also goes through one of the helpers below,
# which counts it and makes the suite exit non-zero if it is wrong.
#
# HOW TO USE IT
#
#   source "$(dirname "$0")/assert.sh"        # near the top of the suite
#   expect_eq       "unsigned webhook refused" 400 "$STATUS"
#   expect_not_eq   "forged webhook not accepted" 200 "$STATUS"
#   expect_contains "error names the field" moodScore "$BODY"
#   finish                                    # the LAST line of the suite
#
# `finish` is what makes the suite able to fail, so a suite that forgets to
# call it is back to being hollow.

# Two counters instead of one, so the summary can say "43 assertions, 2
# failed" rather than just "failed". Knowing how many checks ran matters: a
# suite that silently stopped asserting drops to a small number and that is
# visible, whereas "no failures" looks identical to "no checks".
ASSERT_CHECKS=0
ASSERT_FAILURES=0

# Windows ships a Microsoft Store stub named python3.exe that fails when run.
# Fall back to `python` if `python3` does not actually execute Python.
if ! python3 -c "import sys" >/dev/null 2>&1; then
    if command -v python >/dev/null 2>&1 && python -c "import sys" >/dev/null 2>&1; then
        python3() { command python "$@"; }
        export -f python3 2>/dev/null || true
    fi
fi

# Every helper funnels through here, so the counting and the output format
# live in exactly one place. Called with "yes" or "no" rather than a numeric
# status because at the call sites below `yes`/`no` reads as what it means.
assert_report() {
    ASSERT_CHECKS=$((ASSERT_CHECKS + 1))
    if [ "$1" = "yes" ]; then
        printf '  [ok]   %s\n' "$2"
        return 0
    fi
    ASSERT_FAILURES=$((ASSERT_FAILURES + 1))
    # The detail goes on its own indented line. Failures are what someone
    # will actually read, so they get room rather than being truncated into
    # the same column as the label.
    printf '  [FAIL] %s\n         %s\n' "$2" "$3"
    return 1
}

# The value must be exactly this.
expect_eq() {
    if [ "$2" = "$3" ]; then
        assert_report yes "$1"
    else
        assert_report no "$1" "expected '$2', got '$3'"
    fi
}

# The value must be anything except this. Used for the security checks, where
# the point is "not 200" rather than one specific rejection code - a forged
# signature could reasonably come back 400 or 401, and pinning the test to
# one of them would make it fail on a harmless change while still catching
# nothing extra.
expect_not_eq() {
    if [ "$2" != "$3" ]; then
        assert_report yes "$1"
    else
        assert_report no "$1" "got the forbidden value '$2'"
    fi
}

# The haystack must contain the needle. Uses a `case` glob rather than grep
# so it works on a shell variable without spawning a process, and so an
# empty haystack fails instead of matching.
expect_contains() {
    # An empty needle matches everything, so this would pass without testing
    # anything. That is the most likely way one of these checks rots: the
    # variable holding the expected value stops being populated and the
    # assertion goes quietly green. Fail instead, and say why.
    if [ -z "$2" ]; then
        assert_report no "$1" "the value to look for is empty, so this check proves nothing"
        return 1
    fi
    case "$3" in
        *"$2"*) assert_report yes "$1" ;;
        *)      assert_report no "$1" "expected to find '$2' in: ${3:-(empty)}" ;;
    esac
}

# The haystack must NOT contain the needle. This is the one that checks a
# public endpoint is not leaking something - a licence number in the public
# practitioner directory, for instance.
expect_not_contains() {
    # Same trap in the opposite direction: an empty needle matches, so this
    # would report a confusing failure about finding ''. Say what is actually
    # wrong - the test lost its input.
    if [ -z "$2" ]; then
        assert_report no "$1" "the value to search for is empty, so this check proves nothing"
        return 1
    fi
    case "$3" in
        *"$2"*) assert_report no "$1" "found '$2', which must not be exposed, in: $3" ;;
        *)      assert_report yes "$1" ;;
    esac
}

# For a check whose logic does not fit the helpers above: the caller works
# out true or false itself and reports the verdict.
expect_true() {
    if [ "$1" = "true" ] || [ "$1" = "0" ] || [ "$1" = "yes" ]; then
        assert_report yes "$2"
    else
        assert_report no "$2" "${3:-condition was false}"
    fi
}

# The last line of every suite. Prints a one-line score and exits non-zero
# when anything failed, which is the whole point: this is what gives
# run-all.sh something to detect.
finish() {
    echo
    if [ "$ASSERT_FAILURES" -eq 0 ]; then
        echo "$ASSERT_CHECKS assertions, all passed."
        exit 0
    fi
    echo "$ASSERT_CHECKS assertions, $ASSERT_FAILURES FAILED."
    exit 1
}
