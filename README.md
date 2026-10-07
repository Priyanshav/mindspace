# MindSpace

A mental health platform: daily mood tracking, a supportive social feed, guided
exercises, a video and music library, appointments with verified psychiatrists,
and an AI support assistant.

Java 21 / Spring Boot 3 on the backend, React 18 / TypeScript / Vite on the
front. Postgres for everything that matters, Redis for things that do not.

**Status: complete and working, not launched.** Everything described below runs.
The [Not built yet](#not-built-yet) section is not a wish list — it is the list
of things you would discover the hard way, and the reason this is not open to
real patients today.

---

## Run it

```bash
git clone <this repo> && cd mindspace
docker compose up
```

Then open <http://localhost:3000> and sign in as any account in
[TEST_USERS.md](docs/TEST_USERS.md).

That is the whole setup. No API keys, no accounts anywhere, no configuration.
The AI assistant, the payment provider and the object storage all have offline
implementations that are selected automatically when their credentials are
absent, and each one logs a warning at startup saying it is a stand-in — so
nobody has to wonder why the chatbot's replies are canned or why no money
arrived.

### Without Docker

```bash
# 1. Postgres 16 and Redis 7 running locally
createdb mindspace

# 2. Backend, on :8080
cd backend
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run

# 3. Frontend, on :5173
cd frontend
npm install && npm run dev
```

The dev profile supplies throwaway keys and seeds the demo accounts. Either
`http://localhost:5173` or `http://127.0.0.1:5173` works — the development
CORS allowlist names both spellings, and the two `:3000` equivalents.

---

## What is here

```
mindspace/
├── backend/                Spring Boot API
│   ├── src/main/java/com/mindspace/
│   │   ├── common/         errors, crypto, audit, mail, AI, video, safety
│   │   ├── security/       JWT, RBAC, permission constants
│   │   ├── auth/           signup, sign-in, tokens, password reset
│   │   ├── users/          profiles and settings
│   │   ├── mood/           daily check-ins, the weekly graph, sharing
│   │   ├── social/         posts, comments, likes, follows, reports
│   │   ├── moderation/     the moderation queue and actions
│   │   ├── psychiatrists/  applications, verification, profiles
│   │   ├── appointments/   availability, booking, clinical notes
│   │   ├── exercises/      guided exercises, completions, streaks
│   │   ├── content/        the video and music library, playlists
│   │   ├── chat/           the AI assistant and crisis detection
│   │   ├── billing/        plans, subscriptions, the payment webhook
│   │   ├── media/          uploads and signed URLs
│   │   └── notifications/  the bell
│   └── src/main/resources/db/
│       ├── migration/      22 Flyway migrations + one repeatable
│       └── demo/           demo accounts, dev and staging only
├── frontend/               React client, 26 screens
├── scripts/
│   ├── api-tests/          the API test suite
│   ├── browser/            opens every screen as every role
│   ├── check-*.py          the static checks CI runs
│   └── parse-java-dtos.py  generates the frontend's types from the Java
├── docker-compose.yml      the whole stack, locally
├── render.yaml             the production deployment
└── docs
    ├── SECURITY.md         threat model, crypto, what admins cannot do
    ├── DEPLOYMENT.md       putting it on Render, step by step
    ├── PRICING.md          the plans and what enforces them
    ├── TEST_USERS.md       the demo accounts
    └── LAUNCH_CHECKLIST.md what must be true before real signups
```

---

## The bits worth knowing about

### The weekly mood graph

Always Monday to Sunday, always seven columns, in the **user's own timezone**.
A day with no check-in is drawn as a dashed hatched slot rather than being
skipped, because "I did not log anything on Thursday" is information — and a
graph that silently closes the gap tells you a comforting lie about your week.

### Roles and permissions

Five roles: `USER`, `PSYCHIATRIST_PENDING`, `PSYCHIATRIST_VERIFIED`,
`MODERATOR`, `SUPER_ADMIN`. Permissions are the unit of authorisation — 47 of
them, in a database table — and roles are just bundles of permissions. Every
endpoint names a permission, never a role, so changing who can do something is
a row in a table rather than a redeploy.

`PSYCHIATRIST_PENDING` deserves a mention: an applicant can submit their
application and read their notifications, and nothing else. They cannot post,
cannot be booked, and do not appear in search until a human has approved them.

### What a SUPER_ADMIN cannot do

Read a clinical note. Read a mood entry. Read the assistant conversation.

Not "should not" — cannot. There is no permission that grants it, no override
flag, and no break-glass path. Adding one would take a migration, a new
permission, and a deliberate change to the service. That is the point: the
protection is the absence of a mechanism, not a policy document.

The trade-off is real and worth stating: nobody can help a user recover a
clinical note, and support cannot look at a conversation to debug it. That was
chosen knowingly. See [SECURITY.md](docs/SECURITY.md).

### Crisis handling

Posts, comments and assistant messages are scanned for crisis language. A match
raises a flag for the safety queue and shows the user crisis resources
immediately, in the same response — not after a moderator gets round to it.

The keyword list is a blunt instrument and it is meant to be: it errs towards
false positives, because the cost of showing a helpline to someone who did not
need it is much lower than the cost of missing someone who did.

**The helpline numbers must be dialled by a human before launch.** A wrong
crisis number is worse than none.

### The AI assistant

Behind an `AiChatProvider` interface. The default configuration points at Groq
because it has a free tier and speaks the OpenAI chat-completions shape;
nothing in the code depends on that. With no API key you get
`MockAiChatProvider`, which answers honestly that it is a stand-in rather than
pretending to be a therapist.

It is a support assistant, not a clinician, and it says so. It has a hard
instruction to direct anyone in crisis to real help.

---

## Verification

There is a lot of it, and it is worth understanding what each part catches
because they catch genuinely different things.

```bash
# Static: no database, no build, about 30 seconds
python3 scripts/check-contract-drift.py     # every constant, in every place it is written
python3 scripts/check-nullable-docs.py      # nullable fields must say so
python3 scripts/check-css-variables.py      # no undefined var()
python3 scripts/check-env-documented.py     # .env.example matches the code
python3 scripts/check-doc-links.py          # every documentation link resolves

# Against a running stack
./scripts/api-tests/run-all.sh              # the API, as the app uses it
cd frontend && npm run check:screens        # 26 screens x 5 roles in a browser
cd frontend && npm run check:themes         # all six themes define all 58 colours
./scripts/check-webhook-security.sh          # 11 forged-webhook checks
```

All of it runs in CI on every push. See
[.github/workflows/ci.yml](.github/workflows/ci.yml).

### The frontend's types are generated from the Java

`scripts/parse-java-dtos.py` reads the backend's DTO records and writes
`frontend/src/lib/types.ts`. Not from OpenAPI: springdoc marks almost nothing
as required, so an OpenAPI-driven generator makes every field nullable, which
is technically safe and practically useless — you end up with a null check on
every field and the genuinely nullable ones stop standing out. A Java record
states the difference exactly (`int` cannot be null; `Integer` is boxed for a
reason), and for reference types the javadoc is the source of truth.

This was the single most valuable decision in the project. It caught six
invented or misnamed fields immediately, and the nullability audit built on top
of it caught eleven more whose types were lying.

**If you change a DTO, regenerate:**

```bash
python3 scripts/parse-java-dtos.py && python3 scripts/emit-types.py
```

CI fails if the committed file is stale.

---

## Things that will surprise you

A short list of the non-obvious things, so you find them here rather than at
2am.

**A browser treats `localhost` and `127.0.0.1` as different origins.** Chrome
attaches an `Origin` header to same-origin POSTs, so the Vite proxy does *not*
exempt the app from CORS the way you would expect. The development allowlist
used to name only `localhost:5173`, so a page served from `127.0.0.1:5173`
failed sign-in with a 403 "Invalid CORS request" — while every `curl` test
passed, because curl sends no `Origin`. Worth remembering as a shape: the API
was correct, the tests were correct, and only a browser using the other
spelling of the same machine could see it.

The development allowlist now names all four (`localhost` and `127.0.0.1`, on
`:5173` and `:3000`), so either spelling works. **Production is deliberately
unchanged.** `application-prod.yml` reads a bare `${ALLOWED_ORIGINS}` with no
default and the app refuses to start if it is unset, because a permissive
fallback on a health product is worse than a failed deploy.

**`FIELD_ENCRYPTION_KEY` cannot be rotated.** There is no key-versioning
scheme. Changing it does not re-encrypt anything; it makes every existing
clinical note and licence number permanently unreadable. Generate it once,
write it down somewhere durable, and read
[SECURITY.md](docs/SECURITY.md#key-management) before touching it.

**Notifications are polled, not pushed.** Once a minute, from `AppShell.tsx`.
There is no WebSocket, deliberately — see the comment where the starter
dependency used to be in `backend/pom.xml`.

**`ddl-auto` is `validate` and must stay that way.** Flyway owns the schema. If
Hibernate were allowed to alter tables, the shape of your database would depend
on which version of the code started last.

**Migrations are forward-only.** Never edit a migration that has run anywhere —
Flyway checksums them, and an edit breaks every environment that already
applied it. `V22__fix_theme_names.sql` exists precisely because editing `V2`
was not an option.

**The demo accounts cannot exist in production.** `classpath:db/demo` is only
in the dev and staging Flyway locations. Setting the wrong profile does not
leak them.

---

## Not built yet

Listed plainly, because a feature that half exists is worse than one that does
not, and because most of these matter for launch.

**No real email.** `LoggingMailProvider` is the only implementation. Password
reset and email verification links are written to the application log and
delivered to nobody. `MAIL_PROVIDER` has no default in the production profile,
so shipping without email has to be typed out rather than happening by
accident — but it is still the single biggest blocker to opening signups.

**No JUnit tests.** `backend/src/test` is empty. Verification is the API suite,
the browser checks and the static checks described above. That combination
found every bug in this project's history, including several that unit tests
would have missed because each class was behaving exactly as written. What it
does not give you is fast feedback on one function, or a net that runs without
a database.

**No licence-register integration.** Practitioner verification is entirely
manual: a human reads the licence number, checks it against the public
register, and ticks a box that says they did. The review screen says so and
requires the confirmation explicitly. Nothing automated validates that a
psychiatrist is a psychiatrist.

**No automated media classification.** Nothing checks an upload for nudity,
violence or self-harm content. The content review screen tells the reviewer
they are the only check, because they are.

**No virus scanning.** `virusScanStatus` exists on every asset and is set to
`SKIPPED`. The column is there so that adding a scanner later does not need a
migration; today it scans nothing.

**No video transcoding.** `transcodeStatus` stays `PENDING` forever. Uploaded
video is served as uploaded, so a 4K phone video is streamed to a phone as 4K.
The Redis queue and the worker profile exist; the FFmpeg worker does not.

**No direct messaging.** The tables are in `V19`. Nothing reads or writes them.

**No self-service account deletion.** The permission `account:delete:own`
exists and the settings screen states plainly that deletion is by request. For
a platform holding health data this is a genuine gap, not a nicety —
see [LAUNCH_CHECKLIST.md](docs/LAUNCH_CHECKLIST.md).

**No automated practitioner payouts.** Completed appointments record what is
owed and the platform fee. No money moves. Somebody pays practitioners by hand.

**Saving posts and following people have no UI.** Both endpoints work and are
tested; no button calls them.

**Report reasons are not validated server-side.** The list of reason codes
lives only in `FeedPage.tsx`. The API accepts any string.

**Mood factors and tags are not implemented.** Check-ins have a score and a
note.

**Terms of Service and Privacy Policy are placeholder text.** Both pages carry
a visible draft warning, and `TermsPage.tsx` lists the specific gaps: who the
data controller is, the GDPR Article 9 basis for processing health data,
whether any of this is a regulated medical device, practitioner liability,
consumer law, and HIPAA if it ever touches the US. **This needs a lawyer before
one real person signs up.**

**Public Jitsi rooms are not adequate for clinical sessions.** Anyone who
guesses the room name can join, and no data processing agreement exists.
Documented in `JitsiVideoCallProvider`. Production needs self-hosted Jitsi with
JWT auth, or a provider who will sign a DPA.

---

## Documentation

| Document | What is in it |
| --- | --- |
| [SECURITY.md](docs/SECURITY.md) | Threat model, password and token handling, encryption at rest, what administrators cannot do, and the reporting path |
| [DEPLOYMENT.md](docs/DEPLOYMENT.md) | Deploying to Render, generating keys, configuring the payment webhook, rollback |
| [PRICING.md](docs/PRICING.md) | The plans, what each limit is, and where it is enforced |
| [TEST_USERS.md](docs/TEST_USERS.md) | The demo accounts and what each one is set up to show |
| [LAUNCH_CHECKLIST.md](docs/LAUNCH_CHECKLIST.md) | What must be true before real signups, with the blockers named |
| [BUGS_FOUND.md](docs/BUGS_FOUND.md) | Every bug found while building this, what caused it, and what now prevents it |

---

## Licence

Not yet chosen. Add one before publishing.
