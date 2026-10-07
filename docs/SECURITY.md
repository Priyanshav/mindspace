# Security

How MindSpace protects the data it holds, what it deliberately cannot do, and
what is still missing.

This platform stores mood diaries, clinical notes and conversations with a
support assistant. That is health data about identifiable people. The
consequence of getting this wrong is not embarrassment, it is harm — so this
document states what is actually true rather than what sounds reassuring.

---

## Reporting a vulnerability

Email `security@example.com` — **replace this with a real, monitored address
before launch.** Include what you did, what happened, and what you expected.

We will acknowledge within 3 working days. Please do not open a public issue,
and please do not test against real user accounts.

---

## What is at stake

Ranked by how bad the disclosure would be, because that ordering is what
decides where the effort goes.

| Data | Why it matters |
| --- | --- |
| Clinical notes | A psychiatrist's written assessment. Encrypted at rest; readable only by the author. |
| Assistant conversations | People tell a chatbot things they have told nobody. Encrypted at rest. |
| Mood entries and notes | A daily record of someone's mental state over months. |
| Crisis / safety events | A record that someone was flagged as possibly at risk. |
| Practitioner licence numbers | Identity documents. Encrypted at rest. |
| Appointment history | Who is seeing a psychiatrist, and when. The metadata alone is sensitive. |
| Email addresses, display names | The ordinary things, plus: membership of this platform is itself sensitive. |

That last row is easy to miss. On most products, "this person has an account"
is not a secret. Here it is: knowing someone uses a mental health platform is
disclosure enough. That is why the password reset endpoint answers identically
whether or not the address is registered, and why there is no public directory
of users.

---

## Authentication

**Passwords: Argon2id.** Memory-hard, so an attacker with GPUs gains much less
than they would against SHA-family hashes. Parameters are in
`PasswordHasher`. bcrypt would have been acceptable; Argon2id is the current
recommendation and there was no reason to choose the older option.

Passwords are never logged, never included in an error, and never returned by
any endpoint.

**Access tokens: JWT, 15 minutes.** Short, because a JWT cannot be revoked —
that is the trade-off you accept for stateless verification. Fifteen minutes is
the window in which a stolen access token remains useful.

**Refresh tokens: 30 days, rotating, single-use.** Every refresh issues a new
token and revokes the old one. If a refresh token is presented twice, that means
either a replay or a stolen token, and the response is to **revoke the entire
token family** — every session for that user. Aggressive on purpose: the
alternative is letting an attacker and the real user share an account
indefinitely.

Refresh tokens are stored hashed. A database dump does not yield usable
sessions.

**Account lockout: 5 failed attempts, 15 minutes.** The counter and the lockout
are written in a `REQUIRES_NEW` transaction. That detail is not incidental —
see [Transaction rollback undoing security
controls](#transaction-rollback-undoing-security-controls).

**Sign-in never says which half was wrong.** "Those details didn't match an
account" for both a wrong password and an unknown address. Anything more
specific is an account-existence oracle.

---

## Authorisation

Permissions are the unit of authorisation. There are 47, stored in a database
table, and roles are bundles of them. Every endpoint names a **permission**:

```java
@PreAuthorize("hasAuthority('" + Permissions.MOOD_READ_OWN + "')")
```

Never a role. `hasRole('MODERATOR')` scattered through controllers is how you
end up unable to answer "who can delete a post?" without reading every file,
and unable to change it without a redeploy.

Permission strings are checked in four places by
`scripts/check-contract-drift.py`: the Java constants, the TypeScript
constants, the rows in the seed migration, and the grant strings in the
repeatable migration. Four, because two lists that were parsed with the same
wrong assumption once agreed perfectly while both being wrong — see
[BUGS_FOUND.md](BUGS_FOUND.md) #35.

Every endpoint also scopes to the caller's own id from the token. A permission
grants a *kind* of access, never access to a *specific* person's data.

---

## What a SUPER_ADMIN cannot do

**A SUPER_ADMIN cannot read a clinical note, a mood entry, or an assistant
conversation.**

This is not a policy. There is no permission that grants it, no override flag,
no support tool, and no break-glass procedure. Reading a clinical note requires
being the practitioner who wrote it. Reading a mood entry requires being the
user, or a practitioner the user has explicitly granted access to — and that
grant is revocable by the user at any time, immediately.

Adding an override would require a migration, a new permission, a change to the
service layer, and a code review. That difficulty is the control.

### The trade-off, stated plainly

- Nobody can help a user recover a clinical note. If the practitioner's account
  is gone, so is the note.
- Support cannot look at an assistant conversation to debug a complaint about
  it.
- A court order for a specific clinical note cannot be satisfied by an
  administrator. It requires the practitioner.
- If `FIELD_ENCRYPTION_KEY` is lost, no one can recover the data. Not the
  vendor, not the administrator, nobody.

This was chosen knowingly. On a platform where the sensitive data is a
psychiatrist's assessment of a patient, an administrator who *can* read
everything eventually has a reason to, and every such mechanism is also
available to whoever compromises that account.

Moderators are constrained the same way and more narrowly:
`ModerationTargets.java` is a whitelist of `POST`, `COMMENT`, `CONTENT_ITEM`
and `USER`. A moderation action cannot name a clinical note or a mood entry as
its target, so the moderation tooling has no path to clinical data even by
mistake.

---

## Encryption

### In transit

TLS everywhere, terminated at the edge (Render, or Cloudflare in front of it).
`forward-headers-strategy: framework` so generated links use `https`. HSTS with
a one-year max-age. **No `preload`** — preload is very hard to undo and should
wait until you are certain every subdomain will always be HTTPS.

### At rest

Postgres disk encryption from the managed provider covers the database as a
whole. On top of that, the most sensitive columns are encrypted in the
application with **AES-256-GCM**:

| Column | Why |
| --- | --- |
| `appointment_notes.body_encrypted` | A psychiatrist's clinical assessment. |
| `chat_messages.body_encrypted` | What people tell the assistant. |
| `psychiatrist_profiles.licence_number_encrypted` | An identity document. |

Application-level encryption on top of disk encryption is not belt-and-braces
theatre. It means a database backup, a read replica, a leaked query log or a
support engineer with read access sees ciphertext, not clinical notes. Disk
encryption only protects a stolen physical disk, which is not the realistic
threat for managed Postgres.

GCM rather than CBC, so the ciphertext is authenticated and tampering is
detected rather than silently decrypting to something else. Each value gets a
fresh random nonce; a reused nonce with the same key destroys GCM's guarantees
entirely.

**Mood entries are not column-encrypted.** They are queried, aggregated and
averaged for the weekly graph and the insights, and encrypted columns cannot be
filtered or aggregated in SQL. Encrypting them would mean either loading every
row into the application to compute an average, or storing a searchable copy —
which is the same data with extra steps. They are protected by access control
instead: only the user, and practitioners the user has explicitly granted.
That is a real, deliberate weakening, recorded here so nobody discovers it and
assumes it was an oversight.

### Key management

**`FIELD_ENCRYPTION_KEY` cannot be rotated. Read this before you touch it.**

There is no key-versioning scheme — no key id stored alongside the ciphertext,
no dual-read during rotation. Consequences:

- Changing the key does **not** re-encrypt anything. Every existing encrypted
  value becomes permanently unreadable.
- Losing the key loses every clinical note. There is no recovery path.
- It must be **exactly 32 bytes**, base64 encoded, for AES-256-GCM. A 31-byte
  key fails at startup with an error that does not mention the length. (This
  happened; see [BUGS_FOUND.md](BUGS_FOUND.md) #3.)

```bash
openssl rand -base64 32
```

Generate it once. Store it in a password manager or a sealed envelope, outside
the hosting provider, because a value only Render knows is a value you cannot
restore when you rebuild the service. In `render.yaml` it is `sync: false`
rather than `generateValue: true` for exactly this reason.

Adding key rotation means: a `key_version` column on each encrypted table, a
provider that can decrypt with any known version and encrypt with the current
one, and a background re-encryption job. That is the right design and it is not
built. If this platform holds real clinical notes for more than a pilot, build
it.

`JWT_SECRET` *can* be rotated freely. It signs access tokens, so rotating it
signs everybody out — which is the correct emergency response to a suspected
leak, not a problem.

---

## Payment webhooks

The single most dangerous endpoint in the application, because it is
unauthenticated by design and it grants paid access.

**Signatures are verified before the payload is parsed.** This ordering is the
whole point. Stripe's `Webhook.constructEvent` parses the JSON *before* it
verifies the signature, so an early version of this endpoint answered **HTTP
200 to a completely forged webhook** — a free subscription for anyone who reads
the documentation. The fix calls `Webhook.Signature.verifyHeader` explicitly
first and only then parses.

Also enforced:

- A missing signature header is rejected, not treated as "no signature to
  check".
- In mock mode (no Stripe key) the endpoint returns **503**, not 200. Answering
  200 while granting nothing looks like success to the provider and would
  silence its retries.
- The redirect back from checkout grants nothing. If it did, typing the success
  URL would be a free subscription. Access comes only from the signed webhook.
- Events are recorded before being acted on, so a failure mid-processing is
  visible rather than lost.

`scripts/verify-webhook-security.py` asserts all of this — 11 checks — and runs
in CI.

---

## Recurring classes of bug worth knowing about

These are the failure patterns that actually bit this project, more than once
each. They are documented in full in [BUGS_FOUND.md](BUGS_FOUND.md); they are
here because knowing the *pattern* is what stops the fourth occurrence.

### Transaction rollback undoing security controls

An `@Transactional` service method that throws rolls back **everything** it
did, including the security bookkeeping you wanted to keep.

Failed sign-in is the clearest example: the natural implementation increments
the failure counter and then throws `BadCredentialsException`. The throw rolls
back the increment. The counter never rises, the lockout never triggers, and
brute-force protection does not exist — while the code reads perfectly.

Fixed by putting the counter in a `REQUIRES_NEW` transaction so it commits
independently. Three separate places in this codebase had this bug:
`LoginAttemptService`, `SessionRevoker` (refresh-token reuse detection), and
the audit writer.

**If a security control is recorded inside a transaction that is expected to
fail, it needs its own transaction.**

### Silent key-name mismatches

A string constant that exists in two places and does not match. Nothing fails.
Four occurrences here:

- **Plan feature keys.** The seed said `chatbotMessagesPerDay`, the code read
  `chatbotDailyMessages`. Every paying customer would have silently received
  the free tier's limits.
- **Config keys.** `mindspace.storage.*` versus what `@Value` actually read.
  The configured value is simply never used; the default wins.
- **Permission strings.** A role granted a permission with no matching row. SQL
  accepts it and the role gets nothing.
- **Theme names.** `WARM_SAND` in the Java enum, `high-contrast` in the CSS. So
  the accessibility theme could not be saved *at all*, and any account already
  stored as `WARM_SAND` browsed with **every colour custom property resolving
  to empty** — which on a white background looks close enough to the light
  theme to survive a review.

Now guarded by `check-contract-drift.py` (11 checks), `check-env-documented.py`
and a startup validator for the plan keys.

### Assumed library ordering

The forged-webhook bug above. The SDK's method name implied verify-then-parse;
it parses first. **If a security guarantee depends on the order of operations
inside a library, verify it rather than assuming it.**

### Untyped request bodies

An endpoint taking `Map<String, Boolean>` and reading
`Boolean.TRUE.equals(body.get("patientAttended"))` looks defensive. It is the
opposite: a misspelled key becomes a missing field, which becomes `false`. Two
live bugs from this pattern — a practitioner's "accepting new patients" toggle
always turned their books **off**, and marking a session attended always
recorded a **no-show on a patient's record**. Both returned HTTP 200.

Now: typed request records with `@NotNull` on boxed booleans, so a missing
field is a 400 that names the field. Guarded by `check-contract-drift.py`.

---

## Other protections

**Rate limiting** on sign-in, signup, password reset, the assistant, and
uploads. Per-IP and per-account, in Redis.

**Audit log.** Every privileged action: sign-ins, lockouts, moderation
decisions, verification decisions, clinical note reads, plan changes.
`audit_logs` has **no foreign keys**, on purpose — an FK to `users` meant the
audit insert failed for a user that did not exist yet, which broke signup
entirely, and it would also mean deleting a user destroys the record of what
was done to their account.

**Clinical note access log.** Every read of a note is recorded and shown to the
practitioner who wrote it, so unexpected access is something they can notice
themselves rather than something only an administrator could find.

**Input validation** on every request body, with `@Valid`. Validation messages
say what to do, and never echo the submitted value back — a malformed body gets
a generic `MALFORMED_REQUEST`, deliberately without quoting the request.

**No stack traces to clients.** `GlobalExceptionHandler` returns a code, a
human message and a reference id. The reference id appears in the logs.

**SQL injection** is not reachable through JPA and parameterised queries.
There is no string-concatenated SQL in this codebase.

**Content Security Policy** with `script-src 'self'` — no inline scripts, no
CDNs. `style-src` needs `'unsafe-inline'` because Framer Motion animates by
writing inline `style` attributes and there is no nonce mechanism for the style
*attribute*. `frame-ancestors 'none'` and `X-Frame-Options: DENY` together.
Set at the edge, because they must apply to the HTML document, which Spring
never serves.

**API documentation is disabled in production.** Swagger is a precise,
machine-readable map of every endpoint and parameter, which is more useful to
someone probing the API than to anyone else.

**Uploads** get a size ceiling, a per-plan count limit, a content-type sniff on
the actual bytes rather than the claimed extension, and are served from signed,
expiring URLs.

---

## Known gaps

Stated because a security document that lists only strengths is not a security
document.

1. **No key rotation.** Above. The biggest one.
2. **No virus scanning.** `virusScanStatus` is `SKIPPED` on every asset.
3. **No automated media classification.** Nothing checks an upload for harmful
   imagery. A human reviewer is the only check, and the review screen says so.
4. **No MFA.** Not for users, and — worse — not for `SUPER_ADMIN` either. An
   admin account is compromised by a password alone.
5. **No self-service account deletion.** The permission exists; the flow does
   not. For health data this is a legal exposure, not a missing nicety.
6. **Public Jitsi rooms.** Protected only by an unguessable name. Anyone with
   the name can join a therapy session, and no data processing agreement
   exists.
7. **Report reason codes are not validated server-side.** The list lives only
   in `FeedPage.tsx`.
8. **No penetration test.** Nobody hostile has looked at this.
9. **No dependency scanning in CI.** No Dependabot, no `npm audit` gate, no
   OWASP dependency-check.
10. **Terms and Privacy Policy are placeholder text.** The GDPR Article 9 basis
    for processing health data is not established. This is a launch blocker.

See [LAUNCH_CHECKLIST.md](LAUNCH_CHECKLIST.md) for which of these block real
signups.
