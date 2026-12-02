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

Q() { psql -tAq -c "$1"; }
tok() { curl -s -X POST $API/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"email\":\"$1\",\"password\":\"$2\"}" | python3 -c "import json,sys;print(json.load(sys.stdin)['accessToken'])"; }

PT=$(tok patient@mindspace.local 'PatientDemo!2026')
DR=$(tok doctor@mindspace.local 'DoctorDemo!2026')
AD=$(tok admin@mindspace.local 'AdminDemo!2026')

echo "=== 1. The weekly graph: seeded week, Thursday deliberately missing ==="
curl -s "$API/api/mood/week" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('  week: %s .. %s   logged %d/7   average %s'%(d['weekStart'],d['weekEnd'],d['daysLogged'],d['averageScore']))
for day in d['days']:
    bar = '#'*day['moodScore'] if day['moodScore'] else ''
    mark = ' <- today' if day['isToday'] else (' (future)' if day['isFuture'] else '')
    print('   %-4s %-11s %-6s %-6s%s'%(day['dayLabel'],day['date'],day['moodScore'] if day['moodScore'] else 'none',bar,mark))
print('  prev week:',d['previousWeekStart'],'  next week:',d['nextWeekStart'],'(null once it would be in the future)')
"

echo
echo "=== 2. Insights: streak and week-on-week ==="
curl -s "$API/api/mood/insights" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
d=json.load(sys.stdin)
for k,v in d.items(): print('  %-20s %s'%(k,v))
"

echo
echo "=== 3. One check-in per day (POST creates, PUT edits, range enforced) ==="
echo -n "  has patient logged today? "
# GET /api/mood/today now returns TodaysMoodResponse, which ALWAYS carries an
# "entry" key and sets it to null when there is no check-in. It used to be an
# ad-hoc map that omitted the key entirely, so this read used to be
# d.get('entry', {}).get(...) - which returns None, not {}, once the key exists
# with a null value. An explicit null is the better contract: an absent key
# cannot be told apart from a server that forgot to send it.
curl -s "$API/api/mood/today" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print(d['logged'], d['entry']['moodLabel'] if d['entry'] else '(no check-in yet today)')"
echo -n "  POST today's check-in   -> "
curl -s -w '|%{http_code}' -X POST "$API/api/mood/today" -H "Authorization: Bearer $PT" \
  -H 'Content-Type: application/json' -d '{"moodScore":5,"note":"trying to double log"}' \
 | python3 -c "
import json,sys
raw=sys.stdin.read(); b,c=raw.rsplit('|',1); d=json.loads(b)
print('HTTP',c,d.get('code'),'-',d.get('message'))"
echo -n "  PUT to edit today       -> "
curl -s -w '|%{http_code}' -X PUT "$API/api/mood/today" -H "Authorization: Bearer $PT" \
  -H 'Content-Type: application/json' -d '{"moodScore":4,"note":"felt better after a walk"}' \
 | python3 -c "
import json,sys
raw=sys.stdin.read(); b,c=raw.rsplit('|',1); d=json.loads(b)
print('HTTP',c,'score now',d.get('moodScore'),'/',d.get('moodLabel'))"
echo -n "  score 9 rejected        -> "
curl -s -X POST "$API/api/mood/today" -H "Authorization: Bearer $PT" \
  -H 'Content-Type: application/json' -d '{"moodScore":9}' \
 | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['code'],d['fieldErrors'])"

echo
echo "=== 4. Timezone: the entry date is the USER's date, not the server's ==="
echo -n "  server (UTC) date: "; date -u +%F
Q "SELECT '  patient timezone: '||timezone FROM users WHERE email='patient@mindspace.local';"
Q "SELECT '  entry_date stored: '||max(entry_date) FROM mood_entries WHERE user_id=(SELECT id FROM users WHERE email='patient@mindspace.local');"

echo
echo "=== 5. Sharing: only the patient decides, and revoking really works ==="
PROFILE=$(Q "SELECT id FROM psychiatrist_profiles ORDER BY id LIMIT 1;")
echo -n "  patient's active shares : "
curl -s "$API/api/mood/shares" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys;print([s['psychiatristName'] for s in json.load(sys.stdin)])"
echo -n "  doctor reads shared week-> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/mood/patients/$(Q "SELECT id FROM users WHERE email='patient@mindspace.local';")/week" -H "Authorization: Bearer $DR"
echo -n "  patient revokes         -> "
curl -s -X DELETE "$API/api/mood/shares/$PROFILE" -H "Authorization: Bearer $PT" | python3 -c "import json,sys;print(json.load(sys.stdin)['status'])"
echo -n "  doctor reads again      -> "
curl -s -w '|%{http_code}' "$API/api/mood/patients/$(Q "SELECT id FROM users WHERE email='patient@mindspace.local';")/week" -H "Authorization: Bearer $DR" \
 | python3 -c "
import json,sys
raw=sys.stdin.read(); b,c=raw.rsplit('|',1); d=json.loads(b)
print('HTTP',c,d.get('code'),'-',d.get('message'))"
echo -n "  patient re-grants       -> "
curl -s -X POST "$API/api/mood/shares/$PROFILE" -H "Authorization: Bearer $PT" | python3 -c "import json,sys;print('shared with',json.load(sys.stdin)['psychiatristName'])"

echo
echo "=== 6. An admin cannot read mood data at all ==="
echo -n "  admin -> own mood week            : HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/mood/week" -H "Authorization: Bearer $AD"
echo -n "  admin -> patient's shared week    : HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/mood/patients/$(Q "SELECT id FROM users WHERE email='patient@mindspace.local';")/week" -H "Authorization: Bearer $AD"
echo "  (403 = SUPER_ADMIN holds no mood permission, as decided. No break-glass.)"

echo
echo "=== 7. Audit trail records access but never the mood itself ==="
Q "SELECT '  '||action||'  metadata='||metadata::text FROM audit_logs WHERE action LIKE 'MOOD%' ORDER BY created_at DESC LIMIT 6;"

echo
echo "=== 8. The facts that must hold ==="
# The mood module is the most sensitive thing in the product, so these are
# the assertions rather than prints.
PATIENT_ID=$(Q "SELECT id FROM users WHERE email='patient@mindspace.local';" | tr -d '[:space:]')

# An administrator has no mood permission at all - not a redacted view, none.
# This is the check that catches someone adding a "support can see it too"
# convenience endpoint, which is the most likely way this protection dies.
# The first version asserted 403 here, on the reasoning that "SUPER_ADMIN
# holds no mood permission". It failed the moment it ran, and it was wrong.
# An admin is also a person with an account: /api/mood/week returns THEIR OWN
# week, which needs mood:read:own, which every account has. Denying it would
# mean staff could not use the product they administer.
#
# The real rule is the assertion after this one. Keeping the note because
# "an admin cannot read mood data" is a sloppy summary of "an admin cannot
# read OTHER PEOPLE'S mood data", and only the second is a security rule.
expect_eq "an admin reading their own mood week is allowed, like any user" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/mood/week" -H "Authorization: Bearer $AD")"
expect_eq "an admin cannot read a named patient's mood week" 403 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/mood/patients/$PATIENT_ID/week" -H "Authorization: Bearer $AD")"

# Out-of-range scores must be refused, not clamped. A silently clamped 9
# becomes a 5, and then the weekly graph is a lie rather than an error.
expect_contains "a mood score of 9 is refused and names the field" moodScore \
  "$(curl -s -X POST "$API/api/mood/today" -H "Authorization: Bearer $PT" \
     -H 'Content-Type: application/json' -d '{"moodScore":9}')"

# The audit trail has to record that mood data was accessed without recording
# the mood itself, or the audit log quietly becomes a second copy of the
# clinical data with weaker access rules than the original.
expect_not_contains "the mood audit metadata does not contain a score" '"moodScore"' \
  "$(Q "SELECT coalesce(string_agg(metadata::text, ' '), '') FROM audit_logs WHERE action LIKE 'MOOD%';")"

finish
