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
# Pull one top-level key out of a JSON document on stdin.
J() { python3 -c "import json,sys;print(json.load(sys.stdin).get(sys.argv[1],''))" "$1"; }

PT=$(tok patient@mindspace.local 'PatientDemo!2026')
DR=$(tok doctor@mindspace.local 'DoctorDemo!2026')
MOD=$(tok moderator@mindspace.local 'ModeratorDemo!2026')
PTID=$(Q "SELECT id FROM users WHERE email='patient@mindspace.local';")
DRID=$(Q "SELECT id FROM users WHERE email='doctor@mindspace.local';")

echo "=== 1. Post, then read it back ==="
P1=$(curl -s -X POST $API/api/posts -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d '{"caption":"Two weeks of checking in every day. Small thing, feels big.","visibility":"PUBLIC"}')
echo "$P1" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('  id           :',d['id'][:8])
print('  author       :',d['authorName'],'/',d['authorUsername'],' practitioner badge:',d['authorIsPractitioner'])
print('  visibility   :',d['visibility'],' mine:',d['mine'])
print('  support flag :',d['supportSignal'])"
POST1=$(echo "$P1" | J id)

echo
echo "=== 2. Empty post refused ==="
curl -s -X POST $API/api/posts -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d '{"caption":"   ","visibility":"PUBLIC"}' | python3 -c "import json,sys;d=json.load(sys.stdin);print('  ',d['code'],'-',d['message'])"
echo -n "  bad visibility value -> "
curl -s -X POST $API/api/posts -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d '{"caption":"hi","visibility":"friends-only"}' | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['code'],'-',d['message'])"

echo
echo "=== 3. Crisis language flags for review but the post still goes up ==="
P2=$(curl -s -X POST $API/api/posts -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d '{"caption":"Honestly some days I want to die and I do not know who to tell.","visibility":"FOLLOWERS"}')
echo "$P2" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('  post created :', d['id'][:8], '(NOT blocked - this is deliberate)')
print('  support flag :', d['supportSignal'], '<- frontend shows crisis resources')"
echo -n "  moderation flag row: "
Q "SELECT source||' / '||flag_type FROM moderation_flags WHERE target_type='POST' ORDER BY created_at DESC LIMIT 1;"

echo
echo "=== 4. Likes are a toggle and the counter stays honest ==="
for i in 1 2 3; do
  echo -n "  tap $i -> "
  curl -s -X POST $API/api/posts/$POST1/like -H "Authorization: Bearer $PT" | python3 -c "import json,sys;d=json.load(sys.stdin);print('liked=%s count=%d'%(d['liked'],d['likeCount']))"
done
echo -n "  doctor likes it too -> "
curl -s -X POST $API/api/posts/$POST1/like -H "Authorization: Bearer $DR" | python3 -c "import json,sys;d=json.load(sys.stdin);print('liked=%s count=%d'%(d['liked'],d['likeCount']))"
echo -n "  actual rows in likes table: "
Q "SELECT count(*) FROM likes WHERE target_id='$POST1';"

echo
echo "=== 5. Comments, and the counter ==="
C1=$(curl -s -X POST $API/api/posts/$POST1/comments -H "Authorization: Bearer $DR" -H 'Content-Type: application/json' \
  -d '{"body":"That is a real achievement. Well done."}')
echo "$C1" | python3 -c "import json,sys;d=json.load(sys.stdin);print('  by',d['authorName'],':',d['body'])"
echo -n "  post comment_count now: "
Q "SELECT comment_count FROM posts WHERE id='$POST1';"
echo -n "  post author can delete someone else's comment on their post -> "
curl -s -X DELETE $API/api/comments/$(echo "$C1" | J id) -H "Authorization: Bearer $PT" | python3 -c "import json,sys;print(json.load(sys.stdin)['status'])"
echo -n "  comment_count back to: "
Q "SELECT comment_count FROM posts WHERE id='$POST1';"

echo
echo "=== 6. Visibility is really enforced ==="
echo -n "  guest sees public feed         : "
curl -s "$API/api/feed/public" | python3 -c "import json,sys;d=json.load(sys.stdin);print(len(d['posts']),'posts')"
echo -n "  guest tries the FOLLOWERS post : HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/posts/$(echo "$P2" | J id)"
echo -n "  doctor (not a follower) tries it: HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/posts/$(echo "$P2" | J id)" -H "Authorization: Bearer $DR"
echo -n "  doctor follows patient          -> "
curl -s -X POST $API/api/users/$PTID/follow -H "Authorization: Bearer $DR" | python3 -c "import json,sys;d=json.load(sys.stdin);print('following=%s followers=%d'%(d['following'],d['followerCount']))"
echo -n "  doctor tries it again           : HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/posts/$(echo "$P2" | J id)" -H "Authorization: Bearer $DR"

echo
echo "=== 7. A private post is private ==="
P3=$(curl -s -X POST $API/api/posts -H "Authorization: Bearer $PT" -H 'Content-Type: application/json' \
  -d '{"caption":"Private note to self: ask about sleep next session.","visibility":"PRIVATE"}' | J id)
echo -n "  author sees it in their own feed : "
curl -s "$API/api/feed" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys;d=json.load(sys.stdin);print(any(p['visibility']=='PRIVATE' for p in d['posts']))"
echo -n "  a follower does NOT              : "
curl -s "$API/api/feed" -H "Authorization: Bearer $DR" | python3 -c "
import json,sys;d=json.load(sys.stdin);print(not any(p['visibility']=='PRIVATE' for p in d['posts']))"
echo -n "  fetching it directly             : HTTP "
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/posts/$P3" -H "Authorization: Bearer $DR"

echo
echo "=== 8. Self-follow refused, profile counts ==="
echo -n "  patient follows self -> "
curl -s -X POST $API/api/users/$PTID/follow -H "Authorization: Bearer $PT" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['code'],'-',d['message'])"
curl -s "$API/api/users/dr_okafor" -H "Authorization: Bearer $PT" | python3 -c "
import json,sys
d=json.load(sys.stdin)
print('  dr_okafor: practitioner=%s posts=%d followers=%d following=%d followedByMe=%s'%(
  d['isPractitioner'],d['postCount'],d['followerCount'],d['followingCount'],d['followedByMe']))"

echo
echo "=== 9. Reporting is idempotent and reaches the queue ==="
for i in 1 2; do
  echo -n "  report $i -> "
  curl -s -X POST $API/api/posts/$POST1/report -H "Authorization: Bearer $DR" -H 'Content-Type: application/json' \
    -d '{"reasonCode":"HARASSMENT","details":"testing the report path"}' | python3 -c "import json,sys;print(json.load(sys.stdin)['status'])"
done
echo -n "  rows in reports for that post: "
Q "SELECT count(*) FROM reports WHERE target_id='$POST1';"
echo -n "  open moderation queue size   : "
Q "SELECT count(*) FROM moderation_flags WHERE resolved_at IS NULL;"

echo
echo "=== 10. A practitioner-pending account cannot post ==="
NEW=$(curl -s -X POST $API/api/auth/signup -H 'Content-Type: application/json' -d '{
  "email":"pending2@example.com","username":"pending_doc2","displayName":"Dr Pending",
  "password":"CorrectHorseBattery","timezone":"UTC",
  "applyAsPsychiatrist":true,"acceptedTerms":true,"consentedToHealthDataProcessing":true}' | J accessToken)
echo -n "  pending practitioner posts -> HTTP "
curl -s -o /dev/null -w '%{http_code}\n' -X POST $API/api/posts -H "Authorization: Bearer $NEW" \
  -H 'Content-Type: application/json' -d '{"caption":"hello","visibility":"PUBLIC"}'

echo
echo "=== 11. The facts that must hold ==="
# A private post must be private to a signed-in stranger, not merely absent
# from the feed. Fetching it by id is how that protection actually gets
# tested - hiding a row from a list query is easy, and it is not the same
# thing as refusing to serve it.
# P3 is the PRIVATE post. The first version used P2, the FOLLOWERS post -
# and by this point the doctor has followed the patient, so 200 was the
# correct answer and the assertion failed for a reason that had nothing to do
# with privacy. Getting the fixture wrong is the easiest way to write a test
# that looks strict and tests nothing.
PRIVATE_ID="$P3"
# 404 rather than 403, deliberately: a 403 confirms the post exists, which
# for a private post is itself the leak. Asserted as exactly 404 because
# here the specific code IS the behaviour under test.
expect_eq "a private post reads as absent, not forbidden, to another user" 404 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/posts/$PRIVATE_ID" -H "Authorization: Bearer $DR")"
expect_not_eq "a private post is not served anonymously" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/posts/$PRIVATE_ID")"

# An empty caption must be refused rather than stored as a blank card.
expect_not_eq "an empty post is refused" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST $API/api/posts -H "Authorization: Bearer $PT" \
     -H 'Content-Type: application/json' -d '{"caption":"","visibility":"PUBLIC"}')"

# An account still waiting on licence verification can sign in but must not
# be able to post, because its display name already carries a clinical title.
expect_not_eq "a practitioner-pending account cannot post" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST $API/api/posts -H "Authorization: Bearer $NEW" \
     -H 'Content-Type: application/json' -d '{"caption":"hello","visibility":"PUBLIC"}')"

# The public feed must not require a token, and must not leak email addresses.
PUBLIC_FEED=$(curl -s "$API/api/feed/public")
expect_contains "the public feed is readable without a token" '"posts"' "$PUBLIC_FEED"
expect_not_contains "the public feed does not leak email addresses" '@mindspace.local' "$PUBLIC_FEED"

finish
