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
J() { python3 -c "import json,sys;print(json.load(sys.stdin).get(sys.argv[1],''))" "$1"; }

PT=$(tok patient@mindspace.local 'PatientDemo!2026')
DR=$(tok doctor@mindspace.local 'DoctorDemo!2026')
AD=$(tok admin@mindspace.local 'AdminDemo!2026')
PROFILE=$(Q "SELECT id FROM psychiatrist_profiles WHERE verification_status='APPROVED' ORDER BY id LIMIT 1;")

echo "=== 1. Directory is public and shows no licence number ==="
curl -s "$API/api/psychiatrists" | python3 -c "
import json,sys
for p in json.load(sys.stdin):
    print('  %s  %s  %d %s / %dmin  verified=%s  accepting=%s'%(
      p['displayName'],p['specialties'],p['sessionRateCents']//100,p['currency'],
      p['sessionMinutes'],p['verified'],p['acceptingNewPatients']))
    assert 'licenseNumber' not in p, 'LICENCE NUMBER LEAKED'
print('  (no licenseNumber field present - checked)')"

echo
echo "=== 2. Availability generated from the weekly pattern ==="
curl -s "$API/api/appointments/availability/$PROFILE" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
days=json.load(sys.stdin)
print('  %d days returned'%len(days))
for d in days[:4]:
    free=[s for s in d['slots'] if s['available']]
    print('    %s %s  %2d slots, %2d free'%(d['dayLabel'],d['date'],len(d['slots']),len(free)))
    if d['slots']:
        print('      first slot:',d['slots'][0]['startsAt'],'->',d['slots'][0]['endsAt'])"

echo
echo "=== 3. Book a slot, then try to double book it ==="
SLOT=$(curl -s "$API/api/appointments/availability/$PROFILE" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
for d in json.load(sys.stdin):
    for s in d['slots']:
        if s['available']: print(s['startsAt']); raise SystemExit
")
echo "  chosen slot: $SLOT"
BOOK=$(curl -s -X POST "$API/api/appointments" -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d "{\"psychiatristProfileId\":\"$PROFILE\",\"startsAt\":\"$SLOT\",\"patientNote\":\"Sleep has been poor.\"}")
echo "$BOOK" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('  booked   :',d['status'],d['startsAt'],'->',d['endsAt'])
print('  price    :',d['priceCents']//100,d['currency'])
print('  join url :',d['videoJoinUrl'],'(null until confirmed and near the start)')"
APPT=$(echo "$BOOK" | J id)
echo -n "  same slot again -> "
curl -s -X POST "$API/api/appointments" -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d "{\"psychiatristProfileId\":\"$PROFILE\",\"startsAt\":\"$SLOT\"}" | python3 -c "
import json,sys;d=json.load(sys.stdin);print(d['code'],'-',d['message'])"
echo -n "  slot now shows as taken: "
curl -s "$API/api/appointments/availability/$PROFILE" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
for d in json.load(sys.stdin):
    for s in d['slots']:
        if s['startsAt']=='$SLOT': print('available =',s['available']); raise SystemExit
print('slot not found')"

echo
echo "=== 4. Practitioner confirms; video room appears ==="
curl -s -X POST "$API/api/appointments/$APPT/confirm" -H "Authorization: Bearer $DR" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('  status:',d['status'],' canJoinNow:',d['canJoinNow'])"
echo -n "  room name stored: "
Q "SELECT video_room_name FROM appointments WHERE id='$APPT';"
echo "  (random, no appointment id in it - a Jitsi room's only defence is an unguessable name)"

echo
echo "=== 5. A patient cannot confirm their own booking ==="
echo -n "  patient calls confirm -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' -X POST "$API/api/appointments/$APPT/confirm" -H "Authorization: Bearer $PT"

echo
echo "=== 6. Clinical notes ==="
echo -n "  doctor writes a private note      -> "
curl -s -X PUT "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $DR" -H 'Content-Type: application/json' \
  -d '{"body":"Reports 4-5h sleep. Discussed sleep hygiene. Review in 2 weeks.","shareWithPatient":false}' \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print('saved, shared =',d['sharedWithPatient'])"
echo -n "  stored value is ciphertext        : "
Q "SELECT left(body_encrypted, 44)||'...' FROM appointment_notes WHERE appointment_id='$APPT';"
echo -n "  doctor reads it back              -> "
curl -s "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $DR" | python3 -c "
import json,sys;print(repr(json.load(sys.stdin)['body'][:50]))"
echo -n "  PATIENT tries to read it          -> HTTP "
# Captured into a variable, not just printed, because a few lines below the
# doctor SHARES this note with the patient and 200 becomes the correct
# answer. An assertion at the end of the script would be checking a
# different situation than the one described here. Assert facts at the
# moment they are true.
NOTE_CODE_UNSHARED=$(curl -s -o /dev/null -w '%{http_code}' "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $PT")
printf '%s ' "$NOTE_CODE_UNSHARED"
curl -s "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $PT" | J message
echo -n "  ADMIN tries to read it            -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $AD"
echo "  (403 = SUPER_ADMIN holds no clinical note permission. No break-glass, as decided.)"
echo -n "  doctor shares it with the patient -> "
curl -s -X PUT "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $DR" -H 'Content-Type: application/json' \
  -d '{"body":"Reports 4-5h sleep. Discussed sleep hygiene. Review in 2 weeks.","shareWithPatient":true}' \
  | python3 -c "import json,sys;d=json.load(sys.stdin);print('shared =',d['sharedWithPatient'])"
echo -n "  patient reads it now              -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $PT"
echo "  every read logged:"
curl -s "$API/api/appointments/$APPT/note/access-log" -H "Authorization: Bearer $DR" | python3 -c "
import json,sys
for e in json.load(sys.stdin): print('    %-20s %s'%(e['viewerName'],e['viewedAt']))"

echo
echo "=== 7. Verification: a pending applicant is invisible and unbookable ==="
NEWTOK=$(curl -s -X POST $API/api/auth/signup -H 'Content-Type: application/json' -d '{
  "email":"applicant3@example.com","username":"dr_applicant3","displayName":"Dr Applicant Three",
  "password":"CorrectHorseBattery","timezone":"Europe/Lisbon",
  "applyAsPsychiatrist":true,"acceptedTerms":true,"consentedToHealthDataProcessing":true}' | J accessToken)
NEWPROFILE=$(curl -s -X POST "$API/api/psychiatrists/apply" -H "Authorization: Bearer $NEWTOK" -H 'Content-Type: application/json' \
  -d '{"licenseNumber":"PT-999-XYZ","licenseIssuingBody":"Ordem dos Medicos","specialties":["Anxiety"],
       "languages":["Portuguese","English"],"bio":"Ten years in community mental health.",
       "yearsExperience":10,"sessionRateCents":7000,"currency":"EUR","sessionMinutes":50,"timezone":"Europe/Lisbon"}' | J id)
echo "  applied, profile $NEWPROFILE"
echo -n "  appears in the public directory? : "
curl -s "$API/api/psychiatrists" | python3 -c "
import json,sys;print(any(p['id']=='$NEWPROFILE' for p in json.load(sys.stdin)))"
echo -n "  patient tries to book them       -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' -X POST "$API/api/appointments" -H "Authorization: Bearer $PT" \
  -H 'Content-Type: application/json' -d "{\"psychiatristProfileId\":\"$NEWPROFILE\",\"startsAt\":\"2027-01-04T10:00:00Z\"}"

echo
echo "=== 8. Admin reviews and approves; role is swapped ==="
echo -n "  queue length: "
curl -s "$API/api/admin/psychiatrist-applications" -H "Authorization: Bearer $AD" | python3 -c "
import json,sys;print(len(json.load(sys.stdin)))"
echo -n "  admin opens it, sees the licence : "
curl -s "$API/api/admin/psychiatrist-applications/$NEWPROFILE" -H "Authorization: Bearer $AD" | python3 -c "
import json,sys;d=json.load(sys.stdin);print(d['licenseNumber'],'/',d['licenseIssuingBody'])"
echo -n "  that read was audited            : "
Q "SELECT action FROM audit_logs WHERE action='PSYCHIATRIST_APPLICATION_VIEWED' ORDER BY created_at DESC LIMIT 1;"
echo -n "  a PATIENT tries the same read    -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/admin/psychiatrist-applications/$NEWPROFILE" -H "Authorization: Bearer $PT"
echo -n "  admin approves                   -> "
curl -s -X POST "$API/api/admin/psychiatrist-applications/$NEWPROFILE/approve" -H "Authorization: Bearer $AD" | python3 -c "
import json,sys;d=json.load(sys.stdin);print('verified =',d['verified'])"
echo -n "  roles now                        : "
Q "SELECT string_agg(r.code, ', ') FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=(SELECT id FROM users WHERE username='dr_applicant3');"
echo -n "  in the directory now?            : "
curl -s "$API/api/psychiatrists" | python3 -c "
import json,sys;print(any(p['id']=='$NEWPROFILE' for p in json.load(sys.stdin)))"
echo -n "  their new token has notes perms  : "
NEWTOK2=$(tok applicant3@example.com 'CorrectHorseBattery')
curl -s "$API/api/auth/me" -H "Authorization: Bearer $NEWTOK2" | python3 -c "
import json,sys
p=set(json.load(sys.stdin)['permissions'])
print('clinicalnote:write:own =','clinicalnote:write:own' in p, ' appointment:manage:own =','appointment:manage:own' in p)"

echo
echo "=== 9. The facts that must hold ==="
# The public directory is the one endpoint anyone on the internet can read,
# so it is the one that must not carry a licence number. The seeded licence
# is looked up from the database rather than written here, so the check
# cannot drift away from the seed data.
# The first version read the licence straight out of the database with
# SELECT licence_number, which does not exist: the column is
# license_number_encrypted and it holds ciphertext. The variable came back
# empty and the check below searched the directory for the empty string.
# Worth the note, because it is the good outcome of a bad test - an empty
# needle now fails loudly in assert.sh instead of matching everything, and
# the reason the column is unreadable is that the licence really is
# encrypted at rest.
#
# APPLICANT_LICENCE must match the licenseNumber submitted in section 7. If
# somebody changes that payload and forgets this line the literal check goes
# vacuous, which is why the field-name check below does not depend on it.
APPLICANT_LICENCE="PT-999-XYZ"
DIRECTORY=$(curl -s "$API/api/psychiatrists")
expect_eq "the practitioner directory needs no token" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/psychiatrists")"
expect_not_contains "the public directory carries no licence number field" \
  "licenseNumber" "$DIRECTORY"
expect_not_contains "the public directory does not expose the submitted licence number" \
  "$APPLICANT_LICENCE" "$DIRECTORY"
# Encrypted at rest, so the plaintext must not be in the column either. This
# is the assertion that would catch encryption being switched off, which
# otherwise changes nothing an API test can see.
expect_not_contains "the licence number is not stored in plaintext" \
  "$APPLICANT_LICENCE" \
  "$(Q "SELECT coalesce(string_agg(license_number_encrypted, ' '), '') FROM psychiatrist_profiles;")"

# A patient must not be able to confirm their own booking. Confirmation is
# the practitioner accepting the work; if the patient can do it, the
# practitioner's calendar fills up without their agreement.
expect_eq "a patient cannot confirm their own appointment" 403 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/appointments/$APPT/confirm" -H "Authorization: Bearer $PT")"

# Clinical notes: the patient they are about must not be able to read them,
# and an administrator must not either. Blocked for the admin with no
# break-glass, which was a deliberate decision and is easy to undo by
# accident, so it is asserted.
# Uses the code captured in section 6, before the doctor shared the note.
# Re-requesting it here returns 200, correctly, because by now it IS shared -
# and the first version of this assertion did exactly that and reported a
# security failure that was not one.
expect_eq "a patient cannot read a clinical note that has not been shared" 403 \
  "$NOTE_CODE_UNSHARED"
expect_eq "once the practitioner shares it, the patient can read it" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $PT")"
expect_not_eq "an admin cannot read a clinical note" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/appointments/$APPT/note" -H "Authorization: Bearer $AD")"

# Double booking must be refused by the database, not just hidden by the UI
# removing the slot. Two patients booking the same minute is the failure that
# ends with two people in one video room.
expect_not_eq "the same slot cannot be booked twice" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/appointments" -H "Authorization: Bearer $PT" \
     -H 'Content-Type: application/json' -d "{\"psychiatristProfileId\":\"$PROFILE\",\"startsAt\":\"$SLOT\"}")"

finish
