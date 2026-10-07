#!/usr/bin/env python3
"""
Checks that every API test suite can actually fail.

WHY THIS EXISTS

The five scripts in scripts/api-tests started life as pure `echo`. They
printed what the API returned and trusted a human to notice a wrong answer.
Not one of them contained an `exit 1`, so run-all.sh's "did this suite exit
non-zero?" branch was dead code and the runner reported success on every run
by construction. Its own header claimed the suites asserted that a forged
webhook must not return 200; that check was an echo like all the others.

That is fixed - the facts now go through scripts/api-tests/assert.sh - but the
fix is easy to undo by accident. Someone adds a sixth suite and writes it in
the old style, or deletes the `finish` line while rearranging, and the suite
silently stops being able to fail. Nothing in the output would look different.

So this asserts the three things that make a suite able to fail at all:

  1. it sources assert.sh
  2. its last executable line is `finish`, which is what exits non-zero
  3. it contains at least one expect_* call, so `finish` has something to count

Point 3 matters on its own: a suite that sources the helper and calls finish
but never asserts anything reports "0 assertions, all passed", which is a
green tick for having checked nothing.

Set SUITES_DIR to point this at a different directory. That exists so the
check can be proved to fail against a deliberately broken copy, rather than
being trusted because it printed PASS.
"""
import os
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SUITES_DIR = pathlib.Path(os.environ.get('SUITES_DIR', ROOT / 'scripts/api-tests'))

# run-all.sh is the runner, not a suite, and assert.sh is the helper itself.
NOT_SUITES = {'run-all.sh', 'assert.sh'}

problems = []

if not SUITES_DIR.is_dir():
    print(f"ERROR: {SUITES_DIR} is not a directory.", file=sys.stderr)
    sys.exit(1)

helper = SUITES_DIR / 'assert.sh'
if not helper.exists():
    problems.append(f"{helper.name} is missing, so no suite can fail")

suites = sorted(p for p in SUITES_DIR.glob('*.sh') if p.name not in NOT_SUITES)
if not suites:
    problems.append(f"no test suites found in {SUITES_DIR}")

for suite in suites:
    lines = suite.read_text().splitlines()

    if not any('assert.sh' in line for line in lines):
        problems.append(f"{suite.name} never sources assert.sh, so it cannot fail")

    # The last line that is not blank and not a comment. `finish` has to be
    # last: anything after it never runs, because finish exits.
    executable = [
        line for line in lines
        if line.strip() and not line.strip().startswith('#')
    ]
    if not executable:
        problems.append(f"{suite.name} contains no executable lines")
    elif executable[-1].strip() != 'finish':
        problems.append(
            f"{suite.name} does not end with `finish`, so a failed assertion "
            f"cannot set its exit status (last line: {executable[-1].strip()!r})"
        )

    # Counted with a word boundary so expect_eq, expect_not_eq and the rest
    # all match, but a mention of expect_ inside a comment sentence does not
    # get counted as a call.
    calls = len(re.findall(r'^\s*expect_[a-z_]+\s', suite.read_text(), re.MULTILINE))
    if calls == 0:
        problems.append(
            f"{suite.name} calls finish but never asserts anything, so it "
            f"reports '0 assertions, all passed'"
        )
    else:
        print(f"  [ok] {suite.name:<20} {calls} assertions, ends with finish")

print()
if problems:
    for problem in problems:
        print(f"  [PROBLEM] {problem}")
    print()
    print("FAIL: at least one suite cannot report a failure.")
    sys.exit(1)

print(f"PASS  all {len(suites)} suites source assert.sh, assert something, and end with finish.")
