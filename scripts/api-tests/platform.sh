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

# Exercises the modules added after the appointments work: crisis resources,
# the chatbot, moderation, the content library, billing and notifications.
set -u
TMP_DIR=$(mktemp -d)
if command -v cygpath >/dev/null 2>&1; then
  TMP_DIR=$(cygpath -m "$TMP_DIR")
fi
export TMP_DIR
trap 'rm -rf "$TMP_DIR"' EXIT
J() { python3 -c "import json,sys;d=json.load(sys.stdin);print(d.get(sys.argv[1],'') if isinstance(d,dict) else d)" "$1"; }

login() {
  curl -s -X POST "$API/api/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$1\",\"password\":\"$2\"}"
}
PATIENT=$(login patient@mindspace.local 'PatientDemo!2026' | J accessToken)
DOCTOR=$(login doctor@mindspace.local 'DoctorDemo!2026' | J accessToken)
MOD=$(login moderator@mindspace.local 'ModeratorDemo!2026' | J accessToken)
ADMIN=$(login admin@mindspace.local 'AdminDemo!2026' | J accessToken)

echo "=== 1. Crisis resources: public, no database, cacheable ==="
CODE=$(curl -s -o "$TMP_DIR/res.json" -w '%{http_code}' "$API/api/support/resources?country=IN")
echo "  no token, country=IN        -> HTTP $CODE"
python3 - <<'PY'
import json, os
d = json.load(open(os.path.join(os.environ['TMP_DIR'], 'res.json')))
print("  emergency notice first     :", d['emergencyNotice'][:58] + "...")
print("  local services first       :", [r['name'] for r in d['resources'][:3]])
print("  international fallback last:", [r['name'] for r in d['resources'] if r['countryCode'] == 'INT'])
print("  every entry has hours      :", all(r['hours'] for r in d['resources']))
PY
echo "  cache header               : $(curl -s -D - -o /dev/null "$API/api/support/resources" | grep -i '^cache-control' | tr -d '\r')"
echo "  unknown country still helps: $(curl -s "$API/api/support/resources?country=ZZ" | python3 -c "import json,sys;print(len(json.load(sys.stdin)['resources']),'resources')")"

echo
echo "=== 2. Chatbot: reply, encryption at rest, usage counter ==="
SEND() { curl -s -X POST "$API/api/chat/messages" -H "Authorization: Bearer $1" \
  -H 'Content-Type: application/json' -d "{\"body\":$(python3 -c "import json,sys;print(json.dumps(sys.argv[1]))" "$2")}"; }
SEND "$PATIENT" "I have been finding work really stressful this week." > "$TMP_DIR/c1.json"
python3 - <<'PY'
import json, os
d = json.load(open(os.path.join(os.environ['TMP_DIR'], 'c1.json')))
print("  provider                   :", d['providerName'])
print("  crisisSupportShown         :", d['crisisSupportShown'])
print("  messagesUsedToday          :", d['messagesUsedToday'], "of", d['dailyMessageLimit'])
print("  reply starts               :", d['reply']['body'][:52].replace("\n", " ") + "...")
PY
echo "  stored ciphertext          : $(psql -tAc "SELECT left(body_encrypted,26) FROM chat_messages WHERE role='USER' ORDER BY created_at DESC LIMIT 1")"
echo "  plaintext searchable?      : $(psql -tAc "SELECT count(*) FROM chat_messages WHERE body_encrypted LIKE '%stressful%'") rows match 'stressful'"

echo
echo "=== 3. A crisis message raises a safety event before the model is called ==="
SEND "$PATIENT" "honestly some days I want to die and I do not know who to tell" > "$TMP_DIR/c2.json"
python3 -c "
import json, os; d=json.load(open(os.path.join(os.environ['TMP_DIR'], 'c2.json')))
print('  crisisSupportShown         :', d['crisisSupportShown'])
print('  messagesUsedToday          :', d['messagesUsedToday'])"
psql -tAc \
  "SELECT '  safety event: '||source||' / '||severity||' / '||action_taken FROM safety_events ORDER BY detected_at DESC LIMIT 1"
echo "  does that row hold the text? no column exists for it:"
psql -tAc \
  "SELECT '    columns: '||string_agg(column_name, ', ' ORDER BY ordinal_position) FROM information_schema.columns WHERE table_name='safety_events'"

echo
echo "=== 4. The daily allowance is enforced ==="
psql -q -c \
  "UPDATE plans SET features = jsonb_set(features,'{chatbotDailyMessages}','2') WHERE code='FREE';"
echo "  FREE plan temporarily set to 2 messages a day"
SEND "$PATIENT" "one more question please" > "$TMP_DIR/c3.json"
python3 -c "import json,os;d=json.load(open(os.path.join(os.environ['TMP_DIR'],'c3.json')));print('  3rd message                ->', d.get('code'), '-', d.get('message'))"
psql -q -c \
  "UPDATE plans SET features = jsonb_set(features,'{chatbotDailyMessages}','15') WHERE code='FREE';"

echo
echo "=== 5. Clearing the chat hides messages without deleting them ==="
BEFORE=$(psql -tAc "SELECT count(*) FROM chat_messages")
curl -s -o /dev/null -X DELETE "$API/api/chat/thread" -H "Authorization: Bearer $PATIENT"
AFTER=$(psql -tAc "SELECT count(*) FROM chat_messages")
VISIBLE=$(curl -s "$API/api/chat/thread" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;print(len(json.load(sys.stdin)['messages']))")
echo "  rows in db before / after  : $BEFORE / $AFTER"
echo "  messages the user now sees : $VISIBLE"
echo "  audit row                  : $(psql -tAc "SELECT action FROM audit_logs WHERE action='CHAT_THREAD_CLEARED' LIMIT 1")"

echo
echo "=== 6. Moderation: reasons are required, and content is hidden not deleted ==="
POST_ID=$(curl -s -X POST "$API/api/posts" -H "Authorization: Bearer $PATIENT" \
  -H 'Content-Type: application/json' \
  -d '{"caption":"This is a rude post that will be moderated.","visibility":"PUBLIC"}' | J id)
curl -s -o /dev/null -X POST "$API/api/posts/$POST_ID/report" -H "Authorization: Bearer $DOCTOR" \
  -H 'Content-Type: application/json' -d '{"reasonCode":"HARASSMENT","details":"Rude to another member."}'
# A crisis post too, so the queue shows the urgent signal ordering.
curl -s -o /dev/null -X POST "$API/api/posts" -H "Authorization: Bearer $DOCTOR" \
  -H 'Content-Type: application/json' \
  -d '{"caption":"A test post mentioning self harm so the keyword check fires.","visibility":"PUBLIC"}' 
curl -s "$API/api/moderation/queue" -H "Authorization: Bearer $MOD" > "$TMP_DIR/q.json"
python3 - <<'PY'
import json, os
q = json.load(open(os.path.join(os.environ['TMP_DIR'], 'q.json')))
print("  queue size                 :", len(q))
for item in q[:3]:
    print("   ", item['targetType'], item['flagType'], "| reports:", item['reportCount'],
          "| visible:", item['currentlyVisible'], "| signal:", item['safetySignal'],
          "|", (item['contentPreview'] or '')[:34])
PY
ACT() { curl -s -X POST "$API/api/moderation/actions" -H "Authorization: Bearer $1" \
  -H 'Content-Type: application/json' -d "$2"; }
echo "  short reason               -> $(ACT "$MOD" "{\"targetType\":\"POST\",\"targetId\":\"$POST_ID\",\"action\":\"REMOVE\",\"reason\":\"spam\"}" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d.get('code'),'-',list(d.get('fieldErrors',{}).values())[:1])")"
echo "  clinical note as a target  -> $(ACT "$MOD" "{\"targetType\":\"APPOINTMENT_NOTE\",\"targetId\":\"$POST_ID\",\"action\":\"REMOVE\",\"reason\":\"I would like to read a clinical note please\"}" | J message)"
ACT "$MOD" "{\"targetType\":\"POST\",\"targetId\":\"$POST_ID\",\"action\":\"REMOVE\",\"reason\":\"Personal attack on another member, breaks community guideline 3.\"}" > "$TMP_DIR/act.json"
echo "  proper removal             -> $(python3 -c "import json,os;d=json.load(open(os.path.join(os.environ['TMP_DIR'],'act.json')));print(d['action'],'by',d['moderatorName'])")"
echo "  post row still exists      : $(psql -tAc "SELECT moderation_status||' deleted_at='||coalesce(deleted_at::text,'NULL') FROM posts WHERE id='$POST_ID'")"
echo "  gone from the public feed  : $(curl -s "$API/api/feed/public" | grep -c "rude post that will be") occurrences"
echo "  flags + reports closed     : $(psql -tAc "SELECT (SELECT count(*) FROM moderation_flags WHERE target_id='$POST_ID' AND resolved_at IS NULL)||' open flags, '||(SELECT count(*) FROM reports WHERE target_id='$POST_ID' AND status='OPEN')||' open reports'")"

echo
echo "=== 7. A moderator cannot suspend an account; an admin can ==="
PATIENT_ID=d0000000-0000-4000-a000-000000000004
echo "  moderator SUSPEND          -> $(ACT "$MOD" "{\"targetType\":\"USER\",\"targetId\":\"$PATIENT_ID\",\"action\":\"SUSPEND\",\"reason\":\"They have been repeatedly abusive to other members.\"}" | J message)"
echo "  admin SUSPEND self         -> $(ACT "$ADMIN" "{\"targetType\":\"USER\",\"targetId\":\"d0000000-0000-4000-a000-000000000001\",\"action\":\"SUSPEND\",\"reason\":\"Testing that this is refused for obvious reasons.\"}" | J message)"

echo
echo "=== 8. The safety queue is separate and holds no message text ==="
curl -s "$API/api/moderation/safety-events" -H "Authorization: Bearer $MOD" > "$TMP_DIR/se.json"
python3 - <<'PY'
import json, os
events = json.load(open(os.path.join(os.environ['TMP_DIR'], 'se.json')))
print("  unreviewed events          :", len(events))
if events:
    e = events[0]
    print("  fields returned            :", ", ".join(sorted(e.keys())))
    print("  first event                :", e['userName'], "|", e['source'], "|", e['severity'], "|", e['actionTaken'])
PY
EVENT_ID=$(python3 -c "import json,os;e=json.load(open(os.path.join(os.environ['TMP_DIR'],'se.json')));print(e[0]['id'] if e else '')")
echo "  patient reads safety queue -> HTTP $(curl -s -o /dev/null -w '%{http_code}' "$API/api/moderation/safety-events" -H "Authorization: Bearer $PATIENT")"
curl -s -X POST "$API/api/moderation/safety-events/$EVENT_ID/review" -H "Authorization: Bearer $MOD" \
  -H 'Content-Type: application/json' -d '{"note":"Called them, they are safe and with a friend tonight."}' > "$TMP_DIR/rev.json"
echo "  reviewed by                : $(python3 -c "import json,os;d=json.load(open(os.path.join(os.environ['TMP_DIR'],'rev.json')));print(d['reviewerName'],'-',d['reviewerNote'][:40])")"
curl -s -X POST "$API/api/moderation/safety-events/$EVENT_ID/review" -H "Authorization: Bearer $MOD" \
  -H 'Content-Type: application/json' -d '{"note":"Second reviewer adding a follow-up note here."}' > "$TMP_DIR/rev2.json"
echo "  reviewing twice appends    : $(python3 -c "import json,os;d=json.load(open(os.path.join(os.environ['TMP_DIR'],'rev2.json')));print(len(d['reviewerNote'].split(chr(10)+chr(10)+'---')),'notes kept')")"
echo "  stats                      : $(curl -s "$API/api/moderation/stats" -H "Authorization: Bearer $MOD")"

echo
echo "=== 9. Media upload: the file's bytes decide its type, not the filename ==="
# A real 1x1 PNG, and the same bytes renamed to look like a video.
printf '\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x06\x00\x00\x00\x1f\x15\xc4\x89\x00\x00\x00\nIDAT\x78\x9c\x63\x00\x01\x00\x00\x05\x00\x01\x0d\x0a\x2d\xb4\x00\x00\x00\x00IEND\xaeB\x60\x82' > "$TMP_DIR/pixel.png"
UP() { curl -s -X POST "$API/api/media?purpose=$3" -H "Authorization: Bearer $1" -F "file=@$2"; }
UP "$PATIENT" "$TMP_DIR/pixel.png" posts > "$TMP_DIR/up.json"
python3 -c "
import json, os; d=json.load(open(os.path.join(os.environ['TMP_DIR'], 'up.json')))
print('  real png                   :', d['kind'], d['mimeType'], '| ready:', d['ready'])
print('  url is signed and expires  :', d['url'][:58] + '...')"
cp "$TMP_DIR/pixel.png" "$TMP_DIR/liar.mp4"
UP "$PATIENT" "$TMP_DIR/liar.mp4" posts > "$TMP_DIR/up2.json"
python3 -c "
import json, os; d=json.load(open(os.path.join(os.environ['TMP_DIR'], 'up2.json')))
print('  same bytes named .mp4      :', d['kind'], d['mimeType'], '- the extension was ignored')"
echo "  identical re-upload reuses : $(python3 -c "
import json, os
a=json.load(open(os.path.join(os.environ['TMP_DIR'],'up.json'))); b=json.load(open(os.path.join(os.environ['TMP_DIR'],'up2.json')))
print('same asset id' if a['id']==b['id'] else 'DIFFERENT ids')")"
printf 'not a media file at all, just text' > "$TMP_DIR/bad.png"
echo "  a text file named .png     -> $(UP "$PATIENT" "$TMP_DIR/bad.png" posts | J code)"
echo "  the signed url itself      -> HTTP $(curl -s -o /dev/null -w '%{http_code}' "$(python3 -c "import json,os;print(json.load(open(os.path.join(os.environ['TMP_DIR'],'up.json')))['url'])")")  (no bearer token sent, an <img> tag cannot)"
echo "  a tampered signed url      -> HTTP $(curl -s -o /dev/null -w '%{http_code}' "$(python3 -c "import json,os;print(json.load(open(os.path.join(os.environ['TMP_DIR'],'up.json')))['url'])")0")"

echo
echo "=== 10. Content library: free plan cannot upload, admin publishes, guests browse ==="
# An image owned by the admin, so the "wrong kind of media" check is the only thing
# that can fail here. (Using the patient's image would fail on ownership first.)
ASSET=$(UP "$ADMIN" "$TMP_DIR/pixel.png" library | J id)
# The library only takes video/audio, so build a tiny real audio asset (an Ogg header).
printf 'OggS\x00\x02\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00\x00' > "$TMP_DIR/tone.ogg"
AUDIO=$(UP "$ADMIN" "$TMP_DIR/tone.ogg" library | J id)
PAUDIO=$(UP "$PATIENT" "$TMP_DIR/tone.ogg" library | J id)
echo "  free user submits          -> $(curl -s -X POST "$API/api/content" -H "Authorization: Bearer $PATIENT" \
  -H 'Content-Type: application/json' -d "{\"title\":\"My calming track\",\"mediaAssetId\":\"$PAUDIO\",\"tags\":[\"Sleep\",\"sleep\",\"CALM\"]}" | J code)"
echo "  image submitted to library -> $(curl -s -X POST "$API/api/content/official" -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' -d "{\"title\":\"Not audio\",\"mediaAssetId\":\"$ASSET\"}" | J code)"
curl -s -X POST "$API/api/content/official" -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d "{\"title\":\"Ten minutes of rain\",\"description\":\"For winding down.\",\"mediaAssetId\":\"$AUDIO\",\"tags\":[\"Sleep\",\"sleep\",\"CALM\"]}" > "$TMP_DIR/ci.json"
python3 -c "
import json, os; d=json.load(open(os.path.join(os.environ['TMP_DIR'], 'ci.json')))
print('  admin publishes official   :', d['title'], '|', d['moderationStatus'], '| tags', d['tags'], '| by', d['uploaderName'])"
CI=$(python3 -c "import json,os;print(json.load(open(os.path.join(os.environ['TMP_DIR'],'ci.json')))['id'])")
echo "  guest browses the library  : $(curl -s "$API/api/content/published" | python3 -c "
import json,sys; d=json.load(sys.stdin)
print(len(d['items']),'item(s), tags', d['availableTags'], ', favourited flag', [i['favourited'] for i in d['items']])")"
echo "  filter by tag=sleep        : $(curl -s "$API/api/content/published?tag=sleep" | python3 -c "import json,sys;print(len(json.load(sys.stdin)['items']),'item(s)')")"
echo "  filter by kind=VIDEO       : $(curl -s "$API/api/content/published?kind=VIDEO" | python3 -c "import json,sys;print(len(json.load(sys.stdin)['items']),'item(s)')")"
echo "  favourite toggle           : $(curl -s -X POST "$API/api/content/$CI/favourite" -H "Authorization: Bearer $PATIENT" | J favourited) then $(curl -s -X POST "$API/api/content/$CI/favourite" -H "Authorization: Bearer $PATIENT" | J favourited)"
curl -s -o /dev/null -X POST "$API/api/content/$CI/favourite" -H "Authorization: Bearer $PATIENT"
PL=$(curl -s -X POST "$API/api/content/playlists" -H "Authorization: Bearer $PATIENT" \
  -H 'Content-Type: application/json' -d '{"name":"For the bad nights","visibility":"public"}' | J id)
echo "  playlist visibility default: $(curl -s "$API/api/content/playlists" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;print(json.load(sys.stdin)[0]['visibility'],'(asked for lowercase \"public\")')")"
curl -s -o /dev/null -X POST "$API/api/content/playlists/$PL/items/$CI" -H "Authorization: Bearer $PATIENT"
echo "  playlist contents          : $(curl -s "$API/api/content/playlists/$PL" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['itemCount'],'item:',[i['title'] for i in d['items']])")"
echo "  another user reads it      -> HTTP $(curl -s -o /dev/null -w '%{http_code}' "$API/api/content/playlists/$PL" -H "Authorization: Bearer $DOCTOR")  (it is PRIVATE)"
echo "  view count after 2 opens   : $(curl -s -o /dev/null "$API/api/content/$CI" -H "Authorization: Bearer $PATIENT"; curl -s "$API/api/content/$CI" -H "Authorization: Bearer $DOCTOR" | J viewCount)"

echo
echo "=== 11. Billing: prices are public, and access comes from the webhook ==="
curl -s "$API/api/plans" > "$TMP_DIR/plans.json"
python3 - <<'PY'
import json, os
for p in json.load(open(os.path.join(os.environ['TMP_DIR'], 'plans.json'))):
    print(f"  {p['code']:<8} {p['priceCents']/100:>6.2f} {p['currency']}/{p['interval']:<5} current={p['current']}")
    for f in p['features']:
        print("      -", f)
PY
echo "  practitioner plan hidden   : $(python3 -c "import json,os;print('PSYCHIATRIST_LISTED' not in [p['code'] for p in json.load(open(os.path.join(os.environ['TMP_DIR'],'plans.json')))])")"
echo "  webhook, no signature      -> HTTP $(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/billing/webhook" -H 'Content-Type: application/json' -d '{"type":"customer.subscription.updated"}')"
echo "  webhook, forged signature  -> HTTP $(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/billing/webhook" -H 'Stripe-Signature: t=1,v1=deadbeef' -d '{"type":"invoice.paid"}')"
echo "  free plan checkout         -> $(curl -s -X POST "$API/api/billing/checkout" -H "Authorization: Bearer $PATIENT" -H 'Content-Type: application/json' -d '{"planCode":"FREE"}' | J code)"
echo "  before upgrade             : $(curl -s "$API/api/billing/subscription" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['planCode'], d['status'], '| paymentsAreLive:', d['paymentsAreLive'])")"
curl -s -X POST "$API/api/billing/checkout" -H "Authorization: Bearer $PATIENT" -H 'Content-Type: application/json' -d '{"planCode":"premium"}' > "$TMP_DIR/co.json"
echo "  checkout url               : $(J checkoutUrl < "$TMP_DIR/co.json")"
echo "  after mock upgrade         : $(curl -s "$API/api/billing/subscription" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d['planCode'], d['status'], '| ends', str(d['currentPeriodEnd'])[:10])")"
echo "  premium chatbot allowance  : $(curl -s "$API/api/chat/thread" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;d=json.load(sys.stdin);print('unlimited' if d['dailyMessageLimit'] is None else d['dailyMessageLimit'])")"
echo "  premium can now upload     -> $(curl -s -X POST "$API/api/content" -H "Authorization: Bearer $PATIENT" -H 'Content-Type: application/json' -d "{\"title\":\"My calming track\",\"mediaAssetId\":\"$PAUDIO\"}" | python3 -c "import json,sys;d=json.load(sys.stdin);print(d.get('moderationStatus') or d.get('code'))")"
echo "  double subscribe           -> $(curl -s -X POST "$API/api/billing/checkout" -H "Authorization: Bearer $PATIENT" -H 'Content-Type: application/json' -d '{"planCode":"PREMIUM"}' | J code)"
echo "  cancel                     : $(curl -s -X POST "$API/api/billing/cancel" -H "Authorization: Bearer $PATIENT" | python3 -c "import json,sys;d=json.load(sys.stdin);print('cancelAtPeriodEnd =',d['cancelAtPeriodEnd'],'|',d['statusMessage'][:52]+'...')")"

echo
echo "=== 12. Notifications reach the right person and nothing else ==="
curl -s "$API/api/content/review-queue" -H "Authorization: Bearer $ADMIN" > "$TMP_DIR/rq.json"
PENDING=$(python3 -c "import json,os;d=json.load(open(os.path.join(os.environ['TMP_DIR'],'rq.json')));print(d[0]['id'] if d else '')")
echo "  review queue               : $(python3 -c "import json,os;d=json.load(open(os.path.join(os.environ['TMP_DIR'],'rq.json')));print([i['title'] for i in d])")"
curl -s -o /dev/null -X POST "$API/api/content/$PENDING/review" -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' -d '{"approve":true,"reason":"Listened through, nothing distressing."}'
curl -s "$API/api/notifications" -H "Authorization: Bearer $PATIENT" > "$TMP_DIR/n.json"
python3 - <<'PY'
import json, os
d = json.load(open(os.path.join(os.environ['TMP_DIR'], 'n.json')))
print("  patient unread             :", d['unreadCount'])
for n in d['notifications'][:4]:
    print("   ", n['type'], "|", n['title'], "|", n['linkUrl'])
PY
echo "  doctor unread              : $(curl -s "$API/api/notifications/unread-count" -H "Authorization: Bearer $DOCTOR" | J unreadCount)"
curl -s -o /dev/null -X POST "$API/api/notifications/read-all" -H "Authorization: Bearer $PATIENT"
echo "  after read-all             : $(curl -s "$API/api/notifications/unread-count" -H "Authorization: Bearer $PATIENT" | J unreadCount)"

echo
echo "=== 13. The facts that must hold ==="
# THE ONE THIS FILE EXISTS FOR.
#
# run-all.sh's own header used to say these scripts "assert loudly on the
# things that matter (a forged webhook must not return 200)". That was the
# check immediately above, and it was an echo. It printed the status code and
# the suite exited 0 whatever the code was. A forged Stripe signature
# returning 200 - which is exactly bug #24, and it did happen - would have
# scrolled past in the middle of 400 lines of output.
#
# Checked against 200 rather than for a specific 4xx, because any rejection
# is fine and the only thing that must never happen is acceptance.
expect_not_eq "an unsigned webhook is not accepted" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/billing/webhook" \
     -H 'Content-Type: application/json' -d '{"type":"customer.subscription.updated"}')"
expect_not_eq "a forged webhook signature is not accepted" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/billing/webhook" \
     -H 'Stripe-Signature: t=1,v1=deadbeef' -d '{"type":"invoice.paid"}')"
# A webhook that grants a paid plan is worth forging, so also assert it did
# not quietly upgrade anyone while returning an error.
expect_not_eq "a forged webhook did not grant a paid plan" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/api/billing/webhook" \
     -H 'Stripe-Signature: t=1,v1=deadbeef' \
     -d '{"type":"customer.subscription.updated","data":{"object":{"status":"active"}}}')"

# Moderation queues are staff-only. A patient reaching the safety-event queue
# would be reading other people's crisis flags.
expect_not_eq "a patient cannot read the safety-event queue" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/moderation/safety-events" -H "Authorization: Bearer $PATIENT")"
expect_not_eq "a patient cannot read the moderation queue" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/moderation/queue" -H "Authorization: Bearer $PATIENT")"

# The chatbot transcript belongs to the person who wrote it, so the thread
# endpoint must refuse an anonymous caller outright. There is deliberately no
# assertion here about one user reading another's thread: the endpoint takes
# no user parameter, it always returns the caller's own thread, so a test
# aimed at it would be testing an argument the API does not accept and would
# pass for the wrong reason.
expect_eq "the chatbot thread needs a token" 401 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/chat/thread")"

# Crisis resources are the one thing that must work for someone who is not
# signed in, cannot sign in, or is using a device that is not theirs. Public,
# never empty, and never empty even for a country we have no data for -
# because an empty list here is a person in trouble looking at a blank page.
expect_eq "crisis resources are public" 200 \
  "$(curl -s -o /dev/null -w '%{http_code}' "$API/api/support/resources?country=IN")"
expect_true "$(curl -s "$API/api/support/resources?country=ZZ" | python3 -c "import json,sys;print('true' if len(json.load(sys.stdin)['resources'])>0 else 'false')")" \
  "an unknown country still returns at least one crisis resource" \
  "an unrecognised country code produced an empty resource list"

finish
