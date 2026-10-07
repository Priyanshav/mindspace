#!/usr/bin/env bash
# Part of the MindSpace API test suite. See scripts/api-tests/run-all.sh.
#
# Connection details come from the environment so the same script runs against
# a local checkout, a docker-compose stack and a CI runner. The defaults match
# docker-compose.yml.
API=${API_BASE_URL:-http://127.0.0.1:8080}
PGHOST=${PGHOST:-127.0.0.1}
PGPORT=${PGPORT:-5433}
PGUSER=${PGUSER:-mindspace}
PGDATABASE=${PGDATABASE:-mindspace}
export PGHOST PGPORT PGUSER PGDATABASE PGPASSWORD

# Shared assertion helpers. Sourced rather than copied into each suite so all
# five count failures the same way and - the point of the file - so all five
# can actually fail. Before this existed every check was an echo and no suite
# ever exited non-zero.
source "$(dirname "$0")/assert.sh"

echo "=== 1. Sign in as each seeded role ==="
for cred in "patient@mindspace.local:PatientDemo!2026" "doctor@mindspace.local:DoctorDemo!2026" \
            "moderator@mindspace.local:ModeratorDemo!2026" "admin@mindspace.local:AdminDemo!2026"; do
  EM=${cred%%:*}; PW=${cred#*:}
  curl -s -X POST $API/api/auth/login -H 'Content-Type: application/json' \
    -d "{\"email\":\"$EM\",\"password\":\"$PW\"}" \
    | python3 -c "import json,sys;d=json.load(sys.stdin);print('  %-14s %-24s %2d permissions'%(d['username'],str(d['roles']),len(d['permissions'])))"
done

echo
echo "=== 2. Practitioner applicant signup (previously broken by the audit bug) ==="
# A unique address per run. With a fixed one, the second run of this suite hit
# EMAIL_TAKEN and printed FAILED - which teaches you to ignore the word
# "FAILED", the worst thing a test suite can teach. The mixed case is
# deliberate and is part of what is being tested: emails must be stored
# lowercased, and section 3 relies on it.
STAMP=$(date +%s)
APPLICANT_EMAIL="Applicant+${STAMP}@Example.COM"
APPLICANT_USERNAME="new_doc_${STAMP}"
curl -s -X POST $API/api/auth/signup -H 'Content-Type: application/json' -d "{
  \"email\":\"$APPLICANT_EMAIL\",\"username\":\"$APPLICANT_USERNAME\",\"displayName\":\"Dr Applicant\",
  \"password\":\"CorrectHorseBattery\",\"timezone\":\"Europe/Madrid\",
  \"applyAsPsychiatrist\":true,\"acceptedTerms\":true,\"consentedToHealthDataProcessing\":true}" \
 | python3 -c "
import json,sys
d=json.load(sys.stdin)
if 'permissions' not in d: print('  FAILED:',d); raise SystemExit(1)
p=set(d['permissions'])
print('  roles              :',d['roles'])
print('  permission count   :',len(p))
print('  can create posts   :','post:create' in p,'(correctly denied)')
print('  can book           :','appointment:write:own' in p,'(correctly denied)')
print('  can submit appl.   :','psychiatrist:application:submit' in p)
"
echo -n "  email stored as    : "
psql -tAq -c "SELECT email FROM users WHERE username='$APPLICANT_USERNAME';"
echo -n "  audit row written  : "
psql -tAq -c \
 "SELECT action||' / '||(metadata->>'role') FROM audit_logs WHERE action='USER_SIGNED_UP' ORDER BY created_at DESC LIMIT 1;"

echo
echo "=== 3. Duplicate email differing only by case ==="
# Same address, shouted. Must be refused: emails are unique case-insensitively
# via a unique index on lower(email), because citext is not available on every
# managed Postgres.
curl -s -X POST $API/api/auth/signup -H 'Content-Type: application/json' -d "{
  \"email\":\"$(echo "$APPLICANT_EMAIL" | tr '[:lower:]' '[:upper:]')\",\"username\":\"other_doc_${STAMP}\",\"displayName\":\"X\",
  \"password\":\"CorrectHorseBattery\",\"timezone\":\"UTC\",
  \"applyAsPsychiatrist\":false,\"acceptedTerms\":true,\"consentedToHealthDataProcessing\":true}" \
 | python3 -c "import json,sys;d=json.load(sys.stdin);print('  ',d['code'],'-',d['message'])"

echo
echo "=== 4. Account lockout after 5 wrong passwords ==="
for n in 1 2 3 4 5 6; do
  R=$(curl -s -w '|%{http_code}' -X POST $API/api/auth/login -H 'Content-Type: application/json' \
      -d '{"email":"patient@mindspace.local","password":"wrong-password"}')
  BODY=${R%|*}; CODE=${R##*|}
  echo "  attempt $n -> HTTP $CODE $(echo "$BODY" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['code'],'-',d['message'])")"
done
echo -n "  counter/lock in db  : "
psql -tAq -c \
 "SELECT 'failed_login_count='||failed_login_count||'  locked_until='||coalesce(locked_until::text,'null') FROM users WHERE email='patient@mindspace.local';"
echo -n "  correct password now: "
curl -s -w '|%{http_code}' -X POST $API/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"patient@mindspace.local","password":"PatientDemo!2026"}' \
 | python3 -c "
import json,sys
raw=sys.stdin.read(); body,code=raw.rsplit('|',1); d=json.loads(body)
print('HTTP',code,d.get('code','SIGNED IN'),'-',d.get('message',''))"
echo -n "  lockout audit row   : "
psql -tAq -c \
 "SELECT action||' | '||coalesce(reason,'')||' | '||(metadata->>'lockedForMinutes')||' min' FROM audit_logs WHERE action='USER_LOCKED_OUT' ORDER BY created_at DESC LIMIT 1;"
echo -n "  unlock for later tests: "
psql -tAq -c \
 "UPDATE users SET locked_until=null, failed_login_count=0 WHERE email='patient@mindspace.local' RETURNING 'done';"

echo
echo "=== 5. Refresh rotation and stolen-token detection ==="
LOGIN=$(curl -s -X POST $API/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"doctor@mindspace.local","password":"DoctorDemo!2026","rememberMe":true}')
RT1=$(echo "$LOGIN" | python3 -c "import json,sys;print(json.load(sys.stdin)['refreshToken'])")
RT2=$(curl -s -X POST $API/api/auth/refresh -H 'Content-Type: application/json' \
      -d "{\"refreshToken\":\"$RT1\"}" | python3 -c "import json,sys;print(json.load(sys.stdin)['refreshToken'])")
echo "  rotate once            -> new refresh token issued: $([ -n "$RT2" ] && echo yes)"
echo -n "  replay the OLD token   -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' -X POST $API/api/auth/refresh \
  -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT1\"}"
echo -n "  the replacement token  -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' -X POST $API/api/auth/refresh \
  -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT2\"}"
echo "  (both should be 401: detecting the replay revokes the whole chain)"
echo -n "  theft audit row: "
psql -tAq -c \
 "SELECT action FROM audit_logs WHERE action='REFRESH_TOKEN_REUSE_DETECTED' LIMIT 1;"

echo
echo "=== 6. Default-deny, and 401 vs 403 told apart ==="
show() { printf '  %-26s -> HTTP %s %s\n' "$1" "${3##*|}" "$(echo "${3%|*}" | python3 -c "
import json,sys
try: print(json.load(sys.stdin)['code'])
except Exception: print('(no json body)')")"; }
TOK=$(curl -s -X POST $API/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"patient@mindspace.local","password":"PatientDemo!2026"}' \
  | python3 -c "import json,sys;print(json.load(sys.stdin)['accessToken'])")
show "no token" x "$(curl -s -w '|%{http_code}' $API/api/auth/me)"
show "valid token" x "$(curl -s -w '|%{http_code}' $API/api/auth/me -H "Authorization: Bearer $TOK")"
show "forged token" x "$(curl -s -w '|%{http_code}' $API/api/auth/me -H 'Authorization: Bearer not.a.real.token')"
show "unknown url" x "$(curl -s -w '|%{http_code}' $API/api/does-not-exist -H "Authorization: Bearer $TOK")"
echo "  (401 = refresh and retry; 403 = genuinely not allowed; 404 = typo)"

echo
echo "=== 6b. GET /api/auth/me returns live state, not the token snapshot ==="
curl -s $API/api/auth/me -H "Authorization: Bearer $TOK" | python3 -c "
import json,sys
d=json.load(sys.stdin)
for k in ['displayName','username','timezone','theme','reducedMotion','emailVerified','roles']:
    print('  %-14s: %s'%(k,d[k]))
print('  %-14s: %d'%('permissions',len(d['permissions'])))"
# The theme is read from the database on every /me call rather than baked into
# the token, so a change on another device is picked up without re-signing-in.
#
# This block CHANGES the demo patient's theme, so it has to change it back.
# It did not, and that cost real time. The browser screenshot run signs in as
# this same patient, so it came out in the accessibility theme, and that looked
# exactly like a frontend theming bug. It was not one: the database really did
# say HIGH_CONTRAST, because this test put it there and walked away. A test
# that leaves the fixture dirty does not fail - it makes the NEXT test lie.
#
# So remember the seeded value first and restore it at the end of the block.
# Remembering it is better than writing 'LIGHT' here, because then this test
# cannot drift out of step with the seed script.
patient_theme_now() {
  psql -tAq -c "SELECT theme FROM user_settings WHERE user_id=(SELECT id FROM users WHERE email='patient@mindspace.local');" | tr -d '[:space:]'
}

# Writes one theme name and returns psql's exit status, which is non-zero when
# the CHECK constraint refuses the value. Written once so the long subquery is
# not repeated four times below.
set_patient_theme() {
  psql -tAq -c "UPDATE user_settings SET theme='$1' WHERE user_id=(SELECT id FROM users WHERE email='patient@mindspace.local');" >/dev/null 2>&1
}

SEEDED_THEME=$(patient_theme_now)
echo "  theme the seed script gave this patient: $SEEDED_THEME"

echo -n "  change theme in db, re-call /me with the SAME token: "
set_patient_theme HIGH_CONTRAST
curl -s $API/api/auth/me -H "Authorization: Bearer $TOK" | python3 -c "import json,sys;print(json.load(sys.stdin)['theme'])"

# What the CHECK constraint on user_settings.theme is for: an unknown theme
# name can be stored happily but can never be rendered, because the stylesheet
# looks up [data-theme="..."], finds no block, and every colour variable
# resolves to empty - a page with no colours at all rather than an error. A
# Java enum cannot prevent that, because it cannot stop a stray UPDATE.
#
# This used to assert that one specific name, WARM_SAND, was rejected, because
# V22 retired it. V23 then brought Warm Sand back as a real sixth theme, and
# this line started printing "the constraint is missing!" on every run - a
# false alarm, while run-all.sh still exited 0. Pinning the test to one
# historical name was the mistake. Test the RULE instead:
#   1. a name that is not a theme must be refused
#   2. every name that IS a theme must be accepted
# Check 2 is the half that would have caught V23 being forgotten. Adding a
# seventh theme later cannot make either half lie.
# These go through expect_* rather than echo. The previous version printed
# "NO - the constraint is missing!" for a whole run while run-all.sh still
# exited 0, which is the exact reason assert.sh exists.
set_patient_theme NOT_A_THEME; WROTE_BAD_THEME=$?
expect_not_eq "the database refuses a theme name with no CSS block" 0 "$WROTE_BAD_THEME"

for THEME_NAME in LIGHT DARK TEAL_CALM LAVENDER_DUSK WARM_SAND HIGH_CONTRAST; do
  set_patient_theme "$THEME_NAME"; WROTE_THEME=$?
  expect_eq "the database accepts the real theme $THEME_NAME" 0 "$WROTE_THEME"
done

# Put the fixture back exactly as the seed left it, and assert it went back
# rather than just claiming it did.
set_patient_theme "$SEEDED_THEME"
expect_eq "the demo patient's theme was restored to the seeded value" \
  "$SEEDED_THEME" "$(patient_theme_now)"

echo
echo "=== 7. Password reset does not reveal who has an account ==="
echo -n "  known address   : "; curl -s -X POST $API/api/auth/forgot-password -H 'Content-Type: application/json' -d '{"email":"patient@mindspace.local"}' | python3 -c "import json,sys;print(json.load(sys.stdin)['status'])"
echo -n "  unknown address : "; curl -s -X POST $API/api/auth/forgot-password -H 'Content-Type: application/json' -d '{"email":"nobody@nowhere.test"}' | python3 -c "import json,sys;print(json.load(sys.stdin)['status'])"

echo
echo "=== 8. Swagger UI + OpenAPI reachable in dev ==="
echo -n "  /swagger-ui/index.html -> HTTP "; curl -s -o /dev/null -w "%{http_code}\n" $API/swagger-ui/index.html
echo -n "  documented endpoints   : "; curl -s $API/v3/api-docs | python3 -c "import json,sys;print(len(json.load(sys.stdin)['paths']))"

echo "=== 9. Refresh chain is actually recorded ==="
psql -tAq -c \
 "SELECT '  rows: '||count(*)||'   with replacement pointer: '||count(replaced_by_token_id)||'   revoked: '||count(revoked_at) FROM refresh_tokens;"

echo
echo "=== 10. The facts that must hold ==="
# Everything above prints what the API did and leaves a human to notice a
# wrong answer. These lines assert it. The split is deliberate: the prints are
# for reading when something breaks, the assertions are for CI, which reads
# nothing but the exit code.
expect_eq "no token on /api/auth/me is 401" 401 \
  "$(curl -s -o /dev/null -w '%{http_code}' $API/api/auth/me)"
expect_eq "a forged bearer token is 401" 401 \
  "$(curl -s -o /dev/null -w '%{http_code}' $API/api/auth/me -H 'Authorization: Bearer not.a.real.token')"
# 404 and not 403: an unknown path must not look like a permission problem,
# or every typo turns into a support ticket about access.
expect_eq "an unknown path is 404, not 403" 404 \
  "$(curl -s -o /dev/null -w '%{http_code}' $API/api/does-not-exist -H "Authorization: Bearer $TOK")"
# Checked against 200 rather than a specific error code, because the only
# failure that matters here is "it let me in".
expect_not_eq "the wrong password does not return 200" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST $API/api/auth/login \
     -H 'Content-Type: application/json' \
     -d '{"email":"patient@mindspace.local","password":"definitely-not-the-password"}')"
# Password reset must answer identically for a real and a made-up address,
# otherwise the endpoint is a free tool for checking who has an account.
RESET_KNOWN=$(curl -s -X POST $API/api/auth/forgot-password -H 'Content-Type: application/json' -d '{"email":"patient@mindspace.local"}')
RESET_UNKNOWN=$(curl -s -X POST $API/api/auth/forgot-password -H 'Content-Type: application/json' -d '{"email":"nobody@nowhere.test"}')
expect_eq "password reset cannot be used to enumerate accounts" "$RESET_KNOWN" "$RESET_UNKNOWN"

finish
