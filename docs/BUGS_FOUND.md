# Bugs found while building this

Fifty-four bugs, in order. Each one lists what happened, why it was
invisible, and what now stops it coming back.

#46 to #48 were found by extracting the delivery archive into an empty
directory and running the instructions as written. None could have been found
by reading the code, because the code was correct. What was wrong was the
build and the test harness around it, and each had been passing locally for
hours on state that does not exist in the repository.

#49 to #54 came later still, out of two jobs that sounded cosmetic: adding a
sixth theme and making the palettes warmer. They are the most uncomfortable
entries here, because four of the six are bugs in the tests and checkers
themselves - including the discovery that **not one of the five API test
suites could fail**. Every check in them was a print statement. The runner had
been reporting success for its entire life by construction, and its own header
claimed otherwise.

This exists for two reasons. The obvious one is that "what prevents this now?"
is the only part of a bug that has lasting value. The less obvious one is that
the bugs cluster: **seven patterns account for most of them**, and once you can
name a pattern you find the next instance in minutes instead of days.

The seven patterns:

| Pattern | Count | Worst consequence |
| --- | --- | --- |
| A string that must match in two places, with nothing checking | 6 | Paying customers silently given the free tier |
| `@Transactional` rollback undoing a security control | 3 | Brute-force protection did not exist |
| Documentation asserting a capability the code does not have | 4 | Staging would have exposed the whole API |
| A defensive-looking default that silently chooses the harmful option | 3 | A no-show recorded for a patient who attended |
| Only a real browser could see it | 8 | The accessibility theme blanked the entire palette |
| It only passed because of state that is not in the repository | 3 | The frontend Docker image could not build |
| The check ran, passed, and could not have done anything else | 5 | The entire API test suite was incapable of failing |

---

## The three worst

Read these if you read nothing else.

### #24 — A forged payment webhook returned HTTP 200

`Webhook.constructEvent` **parses the payload before it verifies the
signature**. The endpoint called it inside a `try`, caught
`SignatureVerificationException`, and returned 200 for anything that parsed.
So an entirely forged webhook — no valid signature, no secret needed — was
accepted and acted on. A free subscription for anyone who read Stripe's
documentation.

*Why it was invisible:* the code looked exactly right. A method named
`constructEvent` that takes a signature and throws
`SignatureVerificationException` reads as verify-then-construct. It is not.

*Fixed:* call `Webhook.Signature.verifyHeader` explicitly first, then parse.
Three named exception types, each with its own response.

*Prevented by:* `scripts/verify-webhook-security.py`, 11 checks, in CI, run
against a live endpoint.

*Pattern:* **if a security guarantee depends on the order of operations inside
a library, verify it — do not infer it from the method name.**

### #38 — The fifth theme did not exist, and an unknown theme blanks the palette

The Java enum and the `V2` CHECK constraint said `WARM_SAND`. The TypeScript
union and all five `[data-theme]` CSS blocks said `high-contrast`. Both
directions were broken:

- **`HIGH_CONTRAST` — the accessibility theme the landing page advertises —
  could not be saved at all.** The constraint rejected it.
- Any account already stored as `WARM_SAND` browsed with **every colour custom
  property resolving to empty.** No surfaces, no borders, no gridlines, no
  accents — browser-default black text on nothing.

*Why it was invisible:* an undefined `var()` does not throw. It applies
nothing. On a white background, a page with no palette looks close enough to
the light theme to pass a glance. And nobody tests the theme they do not use.

*Fixed:* enum renamed to `HIGH_CONTRAST`; new forward-only
`V22__fix_theme_names.sql` (editing `V2` would break Flyway checksums
everywhere); a `knownThemeOr()` guard that falls back to light and warns; the
demo seed puts one account on each theme, with high contrast on the admin.

*Prevented by:* theme names now compared **three** ways in
`check-contract-drift.py` — Java vs TypeScript, Java vs the SQL constraint,
Java vs the CSS blocks — plus a browser check that reads the computed value of
all 58 palette properties in each of the six themes.

### #42/#44 — Two request-body key mismatches, both silently harmful

`POST /api/psychiatrists/me/accepting` took `Map<String, Boolean>` and read
`Boolean.TRUE.equals(body.get("acceptingNewPatients"))`. The frontend sent
`{ accepting }`.

`POST /api/appointments/{id}/outcome` took `Map<String, Boolean>` and read
`body.get("patientAttended")`. The frontend sent `{ attended }`.

Neither key matched. `get` returned null, `equals` returned false, and:

- **A practitioner opening their books always closed them.** They would have
  found out when the bookings stopped.
- **Marking a session as attended always recorded a NO-SHOW** — on a patient's
  record, in a mental health platform, where a no-show may affect what they are
  charged.

Both returned HTTP 200. Nothing failed anywhere.

*Why it was invisible:* `Boolean.TRUE.equals(x)` is the null-safe idiom, so it
*looks* like the careful choice. And the frontend's `body` parameter was typed
`unknown`, so TypeScript checked nothing.

*Fixed:* typed request records with **boxed `Boolean` and `@NotNull`**, so a
missing field is a 400 that names the field rather than a silent `false`. The
frontend declares each body against the generated type:
`const body: SetAcceptingRequest = { acceptingNewPatients };`

*Prevented by:* `check-contract-drift.py` now fails on any request body in
`endpoints.ts` that TypeScript cannot check — both the inline `body: { ... }`
form and the unannotated `const body = { ... }` form.

*Pattern:* **silently defaulting a missing field to the more damaging of two
values is the worst available choice.** Make the caller say which one they
mean.

---

## Pattern 1 — A string that must match in two places

Six occurrences. Two would have cost money; one disabled the accessibility
theme.

**#16 Plan feature keys.** The seed wrote `chatbotMessagesPerDay`; the code
read `chatbotDailyMessages`. `limit()` did not find its key, fell back to the
restrictive default, and **every paying Premium customer silently received the
Free tier's limits.** Now: `PlanFeatureKeyValidator` refuses to start the
application on an unrecognised key, plus a CI check against the migration's
`jsonb` literals.

**#17 Config keys.** `mindspace.storage.*` versus what `@Value` actually read.
A mismatch is silent — the `@Value` default wins and the configured value is
never read. Now: storage and billing refuse to start under the prod profile
without their values, so a typo is a failed deploy.

**#34 A permission that no role could hold.** Content review was gated on
`content:publish:official`, conflating "publish platform content" with "judge a
user's upload", so **moderators were bounced off the content review page they
own.** Added `content:review:user-uploads` across seven files. Count is now 47.

**#38 Theme names.** Above.

**#45 A profile that did not exist.** `application.yml` said demo accounts are
seeded "by the dev and staging profiles only". `SecurityConfig` said API
documentation is exposed in "dev and staging only". **There was no
`application-staging.yml`.** So `SPRING_PROFILES_ACTIVE=staging` loaded the base
config: no demo accounts, and **Swagger UI fully exposed**, because the
springdoc shutdown lives only in `application-prod.yml`. Someone would have
stood up staging, believed it configured, and published a machine-readable map
of every endpoint. Now: the profile exists and is documented, and
`check-env-documented.py` fails if a mentioned profile has no config file.

**#35 And a bug in the checker itself.** The drift checker's regex was
`[a-z_]+:[a-z_:]+` — no hyphens. So `content:review:user-uploads` matched in
*neither* Java nor TypeScript. Both sides returned 46, the sets agreed, and it
printed "No contract drift found."

> **Two lists parsed with the same wrong assumption always agree.** A checker
> with a blind spot is worse than no checker, because it is believed.

Permissions are now checked in four places, each with a syntax-appropriate
pattern: the Java constants, the TypeScript constants, the seed rows, and the
grant strings. The grant check also catches a granted string with no seed row —
SQL accepts that silently and the role simply gets nothing.

---

## Pattern 2 — Transaction rollback undoing a security control

Three occurrences, same shape each time: an `@Transactional` method records
something for security reasons and then throws. The throw rolls back the
record.

**#6 The failed-login counter.** Increment, then throw
`BadCredentialsException`. The rollback undid the increment, so the counter
never rose, the lockout never triggered, and **brute-force protection did not
exist** — while the code read perfectly. Fixed with a `REQUIRES_NEW`
transaction in `LoginAttemptService`.

**#7 Refresh-token reuse detection.** Identical bug. Detecting a reused token
is supposed to revoke the whole family and then reject the request; the
rejection rolled back the revocation. Fixed with `REQUIRES_NEW` in
`SessionRevoker`.

**#5 The audit log.** Not a rollback, but the same family: `audit_logs` had
foreign keys to `users`, so the audit insert during signup referenced a user
that did not exist yet and **signup failed entirely**. The FKs were removed —
which also means deleting a user no longer destroys the record of what was done
to their account.

> **If a security control is recorded inside a transaction that is expected to
> fail, it needs its own transaction.**

---

## Pattern 3 — Documentation asserting a capability that does not exist

**#42 A WebSocket API that was never registered.** `pom.xml` pulled in
`spring-boot-starter-websocket`, `MindSpaceApplication`'s javadoc said the web
profile "serves the HTTP and WebSocket API", and `nginx.conf` had a `/ws/`
proxy block with upgrade headers and a one-hour timeout. **No handler was ever
registered and the client never opened a socket.** Notifications are polled
once a minute. All three removed, each replaced with a comment explaining the
absence — because "why are notifications not live?" is a fair question.

**#45 The staging profile.** Above.

**#46 A CI check that could never have run.** In Pattern 6 below, because
its real cause was a leftover file rather than a false claim.

## Pattern 4 — Defensive-looking defaults that choose the harmful option

**#42/#44** above, twice.

**#20 `ALREADY_SUBSCRIBED` blocked every upgrade.** The guard against
double-subscribing also refused a legitimate plan change, so **no existing
subscriber could ever change plan.**

**#23 The webhook answered 200 in mock mode.** Which looks like success to a
real provider and would silence its retries. Now 503.

---

## Pattern 5 — Only a real browser could see it

Eight bugs. Every automated check was green when these were found.

**#33 Nobody could sign in.** `POST /api/auth/login` returned 403 "Invalid CORS
request" from a browser and 200 from `curl`. Two causes at once: **Chrome
attaches an `Origin` header to same-origin POSTs**, so the Vite proxy does not
exempt the app from CORS the way you would assume; and the page was served from
`127.0.0.1:5173` while the allowlist named `localhost:5173` — the same machine,
a different origin. `curl` sends no `Origin`, so every API test passed.

**#31 The most important button on the landing page was illegible.**
`.landing__nav-links a` out-specified `.btn--primary` and repainted the "Create
an account" label muted grey on solid blue — roughly 2:1 contrast. Fixed with
`> a:not(.btn)`, which also let two `!important` declarations be deleted; they
were an earlier workaround for the same root cause.

**#32 Ten undefined CSS custom properties.** `--info-surface`,
`--warning-text`, `--accent-strong`, `--focus-ring`, `--radius-xs`,
`--space-7` and others. An undefined `var()` silently applies nothing.
Prevented by `check-css-variables.py`, which also reports a variable defined in
only some themes.

**#34 A moderator bounced off their own page.** Above.

**#38 The blank palette.** Above.

**#41 Three mood-graph layout bugs, in one component.**
- The dashed hatched "missing day" slot rendered as **nothing** — collateral
  damage from #38, since its border and hatch colours were undefined variables.
- Scale labels escaped the card and "Very low" was clipped. `.mood-graph__grid`
  used `inset: 0 0 34px 0`, and **an absolutely-positioned child resolves
  against the padding box**, so `left: 0` sat at the chart's outer edge rather
  than after the 76px reserved for labels.
- Day labels overlapped the caption by exactly 18px. A score-5 bar is exactly
  `CHART_HEIGHT`, but the column also needs 34px for its label, so the column
  grew to 214px inside a 180px box — **overflowing by precisely the height of
  the element it collided with.** Fixed by making the height
  `CHART_HEIGHT + DAY_LABEL_HEIGHT`, with both numbers defined once in the TSX
  and handed to the CSS as custom properties.

**#36 A guaranteed 403 on every dashboard load.** `DashboardPage` called
`/api/appointments/mine` for every role, so moderators got a red console error
every time. Now gated on the permission.

**#37 A deliberate 401 on every page load.** Session restore called `me()`, let
it 401, and relied on retry-after-refresh: three requests instead of two, and a
red console error on every normal page view — which **buried the real 401s.**

> Four of these were invisible to the compiler, the type generator and the API
> tests, and two of them were the *most* important thing on their screen.

---

## Pattern 6 — It only passed because of state that is not in the repository

Both of these were green for hours. Both were found within minutes of doing
the one thing that had not been done: unzipping the archive somewhere empty
and following the README.

**#46 A CI check that could never have run, guarding nothing.** The
`static-checks` job had a step called "The committed TypeScript types still
match the Java records". It ran `parse-java-dtos.py`, then `emit-types.py`,
then diffed the result.

`emit-types.py` reads `scripts/build/openapi.json` — the OpenAPI document of a
*running* backend — because that is how it distinguishes a public DTO from an
internal one. `static-checks` starts no backend. So the step died on a missing
file with a bare `FileNotFoundError`, which means:

* that job was **red on every possible run**, and
* the diff it existed to perform **never happened in any job**. The one job
  with a live backend, `end-to-end`, captured `openapi.json` and then ran only
  the parser — never the emitter.

Two halves of one check, each holding what the other needed. Locally it always
passed, because `scripts/build/openapi.json` was lying around from an earlier
run and never cleaned up.

The sibling script made it harder to see by being *correctly* lenient:
`parse-java-dtos.py` treats `openapi.json` as an optional cross-check and
prints a friendly note when it is absent. Read side by side, the file looks
optional. It is optional for one script and mandatory for the other, and
nothing said so.

Fixed in three places. `emit-types.py` now checks both of its inputs and exits
with an explanation and the exact commands to produce them, instead of a
traceback — with a comment saying why the requirement is hard here and soft in
the parser. The regenerate-and-diff step moved into `end-to-end`, immediately
after the `openapi.json` capture, the only place it can honestly run.
`static-checks` keeps the parser alone, which needs nothing but the source
tree.

**#47 `@types/node` was never declared, so the frontend image could not
build.** `vite.config.ts` imports `node:path` and reads `__dirname` and
`process.env`. `@types/node` was not in `devDependencies` and not in
`package-lock.json`. It had been present all along as somebody else's
transitive dependency; regenerating the lock file earlier that day removed it.

`npm run build` is `tsc --noEmit && vite build`, and it is the build command in
`frontend/Dockerfile` and in the CI frontend job. So this was not a local
inconvenience: **the frontend Docker image would fail to build, and the CI
frontend job would be red.** Four type errors, none of them in application
code.

Why it stayed hidden: a populated `node_modules` from before the lock file was
regenerated. Every `tsc --noEmit` for hours read types from a package that the
lock file no longer installs.

Fixed by declaring `@types/node` in `devDependencies` and adding `"node"` to
`types` in `tsconfig.json`, so the requirement is stated in both places rather
than satisfied by accident. Verified the way it should have been all along: a
fresh directory, `npm ci` from the lock file alone, then `npm run build`.

**#48 The API suite reported success over a suite that could not sign in.**
`run-all.sh` verified that `psql` was on `PATH` but never that it could
connect. Pointed at the wrong port it printed "All suites ran." over a run
full of tracebacks. Written up in full under "Four bugs in the checkers
themselves", because that is what it was.

> A passing check in the directory you built in is not evidence. It is a
> cache. The only trustworthy run is the one that starts from nothing but the
> repository.

---

## Pattern 7 - The check ran, passed, and could not have done anything else

The worst pattern in this document, and the last one found. Every other
pattern is a bug in the product. This one is a bug in the evidence, which
means it hides the others.

**#51 Not one of the five API test suites could fail.** They read well. Sixty
or so checks across auth, mood, social, appointments and platform, printing
what the API returned for each. `run-all.sh` collected the suites, checked
each one's exit status, accumulated the failures and exited 1 if any failed.

Not one of the five suites contained a single `exit 1`. Every check was an
`echo`. So the failure branch in the runner was dead code that could not
execute, and "All suites ran." was not a result - it was a certainty. The API
could have been returning 500 to every request and the output would have
looked much the same to anybody not reading all four hundred lines.

The thing that should have caught it was the header of `run-all.sh`, which
said the scripts *"assert loudly on the things that matter (a forged webhook
must not return 200)"*. That specific check was:

```bash
echo "  webhook, forged signature  -> HTTP $(curl -s -o /dev/null -w '%{http_code}' ...)"
```

It printed the status code. Bug #24 in this document is a forged Stripe
webhook that returned HTTP 200 and granted a paid subscription. The test
written to stop #24 coming back would have printed `HTTP 200` and passed.

What stops it now: `scripts/api-tests/assert.sh`, sourced by all five suites.
The informative prints stay - seeing the shape of a response is genuinely
useful when something breaks - but every fact that *must* hold goes through
`expect_eq`, `expect_not_eq`, `expect_contains` or `expect_not_contains`,
which count it, and every suite ends with `finish`, which exits non-zero if
anything failed. Forty assertions now, and the first thing they did was fail.

Because that fix is easy to undo by accident - add a sixth suite in the old
style, or delete a `finish` line while rearranging - there is now
`scripts/check-test-assertions.py`, which refuses to pass unless every suite
sources the helper, asserts at least one thing, and ends with `finish`. The
third condition matters on its own: a suite that sources the helper and calls
`finish` but never asserts anything reports *"0 assertions, all passed"*,
which is a green tick for having checked nothing. Proved by running it against
a copy with one `finish` deleted and one deliberately hollow suite added, and
watching it exit 1 naming both.

**#52 The theme checker kept its own list of the themes.**
`check-theme-completeness.mjs` exists specifically to catch a theme that is
declared somewhere but has no CSS block - bug #38, where an unknown theme
blanks every colour on the page. It opened a real browser, set `data-theme` to
each theme in turn, and read the computed value of all 58 custom properties.

Against a hardcoded array of five theme names.

Warm Sand was added as a sixth theme - to the Java enum, the SQL constraint,
the TypeScript union and `themes.css` - and this checker went on checking the
same five and went on printing *"All five themes define every property they
use."* It passed. The one theme nobody had verified was the new one.

A checker holding its own copy of a list is just one more place for the list
to be wrong, and the worst place, because a green check gets believed. It now
parses the names out of `ThemePreference.java`, which is what the backend
actually stores, and exits 1 if it cannot find or parse that file rather than
falling back to a default.

**#46 A CI check that could never have run** is the same shape and is written
up under Pattern 6. **#48 the API suite that checked `psql` existed rather
than that it worked** is in the checkers section below. **#50 a test that
printed "the constraint is missing!" on every run while exiting 0** is in the
list below.

The uncomfortable arithmetic: of the checkers listed in this document as "what
stops it now", **seven have themselves been found broken** at some point. A
checker with a blind spot is worse than no checker, because no checker at
least leaves you suspicious.

---

## The rest, in order

1. **A CHECK constraint with a subquery.** Postgres does not allow it; the rule
   moved to the service layer.
2. **`inet`, `citext` and `char(n)` are not portable.** Replaced with
   `varchar(45)`, `varchar` plus a unique index on `lower(email)`, and
   `varchar`. Managed Postgres does not always have the extensions.
3. **The dev field-encryption key was 31 bytes.** AES-256 needs exactly 32, and
   the error does not mention the length.
4. **Flyway ordering.** Reference data split into `V21` plus a repeatable
   `R__role_permission_grants.sql`, so grants can be edited without a new
   version.
8. **A generic `AuthenticationException` handler swallowed sign-in messages**,
   turning every specific reason into the same opaque response.
9. **No token and no permission were indistinguishable.** Now a JSON entry
   point returns 401 and an access-denied handler returns 403.
10. **Unknown URLs returned 500.** `NoResourceFoundException` now maps to 404.
11. **`replacedByTokenId` was never set**, so the refresh chain could not be
    followed during an investigation.
12. **`GET /api/auth/me` did not exist**, so the client had to decode the JWT
    to learn its own permissions.
13. **The like counter was off by one.** A `@Modifying` update does not refresh
    the entity already in the persistence context, so reading the post back
    returned the stale value. Counted from the likes table instead.
14. **The demo mood seed's Thursday gap was invisible** because the graph drew
    nothing for a missing day. See #41.
15. **`NOT NULL REFERENCES ... ON DELETE SET NULL`.** Contradictory: the FK
    tries to write null into a column that forbids it, so **account deletion
    was blocked** by a constraint pair that cannot both be satisfied.
18. **`jsonb` columns need `@JdbcTypeCode(SqlTypes.JSON)`.** Without it
    Hibernate binds them as `varchar` and Postgres refuses.
19. **`(:clearedAt IS NULL OR ...)` in JPQL** — a pattern that works in native
    SQL but not there. **Every chatbot message returned 500.**
21. **The content view count was off by one**, same cause as #13.
22. **`/api/media/local/**` returned 401 to `<img>` tags**, because a browser
    does not attach an `Authorization` header to an image request.
25. **A frontend `*.kind` narrowing was too broad**, so an impossible branch
    type-checked.
26. **Six invented or misnamed frontend fields**, caught the moment the types
    were generated from the Java rather than written by hand.
27. **Eleven DTO fields whose TypeScript types were lying.** The generator
    infers nullability from the javadoc; a `@param` that forgets to mention
    null produces a type promising a value is always present. Prevented by
    `check-nullable-docs.py`, which reads the **Flyway migrations** for column
    nullability — an earlier version used JPA annotations and produced pure
    noise.
28. **`toNoteResponse` silently omitted the clinical note body.** Renamed to
    `toNoteMetadataOnly`, with an explicit `withBody(...)`.
39. **Theme preference had no write endpoint.** `ThemePreference` was seeded,
    read by `/api/auth/me`, and **never written.** The picker saved to
    localStorage only, so the choice did not follow a user to a new device —
    contradicting the enum's own javadoc. Added
    `PATCH /api/users/me/settings`.
40. **Invalid enum values returned 500** with an opaque reference id instead of
    a 400 — on *every* endpoint taking an enum. Added a
    `HttpMessageNotReadableException` handler: unknown enum becomes a 400
    listing the accepted values; anything else becomes `MALFORMED_REQUEST`,
    deliberately without echoing the request body back.
43. **A bug in the type generator: a Java primitive marked nullable.**
    `TodaysMoodResponse` declares `boolean logged` and its javadoc says "so the
    client never has to consider a third, null state". The nullability
    heuristic searched that sentence for the word "null", found it, and emitted
    `logged: boolean | null` — **from a sentence whose entire purpose was to
    say the opposite.** A primitive cannot be null; the javadoc is no longer
    allowed to override the language. *A heuristic that looks for a word cannot
    tell assertion from denial.*

---

### #49 to #54 - found while adding a sixth theme

Six bugs out of two jobs that sounded like decoration: add Warm Sand back as a
real sixth theme, and re-tune every palette to be warmer and less saturated.
Four of the six are in the tests.

**#49 Two divergent copies of the code generator.** `frontend/scripts/` held
`emit-types.py` and `parse-java-dtos.py`: abandoned earlier copies of the
scripts that live in `scripts/`, 80 and 62 lines different, still carrying
hardcoded `/data/mindspace` and `/tmp` paths and none of the input guards
added later. Nothing referenced them - not CI, not `package.json`, not the
README. They were exactly the kind of file somebody opens, edits, runs
successfully, and cannot work out why their change had no effect. Deleted.

**#50 A test that raised a false alarm every run, left the fixture dirty, and
exited 0 anyway.** `auth.sh` asserted that the *retired* theme name
`WARM_SAND` was refused by the database, because `V22` had retired it. `V23`
then brought Warm Sand back as a real sixth theme, so the write succeeded, and
the test printed **"NO - the constraint is missing!"** on every run while the
suite exited 0. That is #51 in miniature.

Worse was the second half. The block changed the demo patient's theme twice
and never changed it back. The browser screenshot run signs in as that same
patient, so it rendered in the accessibility theme - grey mood bars, black
text - and that looked exactly like a frontend theming bug. Time went into
suspecting stale `localStorage` beating the server's value. The app was
correct throughout: the database really did say `HIGH_CONTRAST`, because a
test had put it there and walked away. **A test that leaves the fixture dirty
does not fail; it makes the next test lie.**

Fixed three ways: the assertion now tests the *rule* (a name with no CSS block
must be refused, and every name that is a theme must be accepted) rather than
one historical name, so adding a seventh theme cannot make it lie; the seeded
value is read before the block and restored after it, and the restore is
asserted rather than assumed; and the second half of the rule - every real
theme name is accepted - is the half that would have caught `V23` being
forgotten entirely.

**#51 Not one API test suite could fail.** See Pattern 7. The whole harness
was print statements; `run-all.sh` could not have reported a failure.

**#52 The theme checker kept its own list of five themes.** See Pattern 7. It
passed while never checking the theme that had just been added.

**#53 A success colour that failed WCAG by 0.12.** The new
`scripts/check-colour-contrast.py` parses the real values out of `themes.css`,
implements the WCAG relative-luminance formula longhand, and checks 162 colour
pairs across the six themes. Its first run failed the light theme: `--success`
at `#3d7a52` gives **4.38:1** against the surface, where body text needs
4.5:1. Nothing about it looks wrong. It is a perfectly ordinary green. No
amount of staring at the screenshot would have found it, and the person most
likely to be affected is the person least likely to file a bug about it. Now
`#38714b`.

That checker is the reason the whole palette pass was safe to do at all.
"Make it calmer" and "make it unreadable" are the same edit - lower the
contrast between text and background - so the pleasant half of this work is
taste and the readable half is arithmetic. Only one of those halves should be
done by eye. Proved to fail three ways: a pale grey `--text` (2.26:1), two
identical adjacent mood-graph bars, and a missing `--accent-text` in
warm-sand.

**#54 Five of the first assertions written for #51 were wrong.** The forty new
assertions were run immediately, and the first run exited 1 with five
failures. Every one was in the new test code, not the application:

1. *"an admin cannot read their own mood week"* expected 403. An admin is also
   a person with an account; `/api/mood/week` returns **their own** week,
   which needs `mood:read:own`, which every account has. "An admin cannot read
   mood data" is a sloppy summary of "an admin cannot read *other people's*
   mood data", and only the second is a security rule.
2. *"a private post is not served to another user"* used the wrong fixture -
   the `FOLLOWERS` post rather than the `PRIVATE` one - and by that point in
   the script the doctor had followed the patient, so 200 was correct.
3. *"the public directory does not expose the licence number"* read
   `licence_number` from the database. The column is
   `license_number_encrypted` and holds ciphertext, so the value came back
   empty and the assertion searched the directory for the empty string.
4. That empty value is what exposed the empty-needle hole in the assertion
   helper itself, listed in the checkers section below.
5. *"a patient cannot read the clinical note about them"* expected a refusal.
   Two lines earlier in the same script the practitioner **shares** the note
   with the patient, so 200 was correct and the assertion was reporting a
   security failure that did not exist.

The common thread in three of the five: **an assertion written at the end of a
script asserts the state at the end of the script, not the state described by
the section heading it was copied from.** A fixture is mutable state, and a
test suite is a program that mutates it. Where a fact is only true at one
moment - a note before it is shared, a status code before an account is
unlocked - the value has to be captured at that moment and asserted later,
which is what `NOTE_CODE_UNSHARED` in `appointments.sh` now does.

The reassuring reading is that five wrong assertions were caught in one run by
the mechanism they were part of. The unreassuring reading is that all five
would have passed silently as `echo` lines, and that is what they were an hour
earlier.

---

## Bugs in the checkers themselves

Worth their own section, because a broken checker reports success.

This heading used to read "Four bugs in the checkers themselves". The count
went stale twice while the list grew, which is the same failure this whole
document is about, so the number is gone.

1. **#35 the hyphen blind spot.** Above. Reported "No contract drift found"
   while both sides were wrong.
2. **A lexicographic version sort** made the migration reader pick up the
   superseded `V2` instead of `V22`, so it validated against the constraint
   that had already been replaced.
3. **A fixed-width regex window** swallowed `NO_SHOW` from the following type
   declaration, silently merging two enums.
4. **#48 The API suite checked that `psql` existed, not that it worked.**
   `run-all.sh` guarded its database assertions with `command -v psql`. Being
   on `PATH` is not the same as being able to connect. Pointed at the wrong
   port, every direct-database assertion failed silently — including the line
   in `auth.sh` that clears the lockout the auth suite creates *on purpose*.
   So the demo patient stayed locked, every later sign-in returned 401, the
   output filled with Python `KeyError` tracebacks, and the suites still
   exited 0. `run-all.sh` printed **"All suites ran."**

   A misconfigured database turned the entire suite into noise and reported
   success. Now it opens a real connection, refuses to start if it cannot, and
   echoes the host, port, user and database it connected to — because "which
   database did it actually talk to?" is the first question when the output
   looks wrong. Verified by pointing it at the wrong port and watching it exit
   1 with an explanation.

5. **#52 the theme checker's own list of five themes.** Above. Passed while
   never once checking the sixth theme.
6. **An empty needle matched everything.** `expect_contains` and
   `expect_not_contains` in the new assertion helper take the value to look
   for as an argument and glob-match it. An empty argument matches any string,
   so an assertion whose expected value had quietly stopped being populated
   would pass without testing anything - precisely how a check rots without
   anyone noticing. Found within minutes of writing them, because #54 below
   fed one of them an empty value. Both now refuse an empty needle and say
   *"this check proves nothing"*.

And one more that was a measurement artefact rather than a bug: reading a
computed style in the same task as the attribute write made theme colours
appear to lag one theme behind. Every "the fix didn't work" moment is worth
suspecting the measurement first.

---

## What actually found these

Ranked by how much they earned.

**1. Generating the frontend's types from the Java records.** Caught six
invented fields immediately (#26), and the nullability audit built on top of it
caught eleven more whose types were lying (#27). The ad-hoc-map refactor it
motivated then exposed the two request-body mismatches (#42, #44) — the most
harmful pair in the whole list.

**2. Opening the app in a browser.** Eight bugs (#31–#38, #41), including the
one where nobody could sign in, the illegible primary button, the moderator's
inaccessible route, and the theme that blanked the palette. **Every automated
check was green when these were found.**

**3. Writing a checker for each bug class, then proving it fails.** Every check
in `scripts/` was verified by reintroducing the real bug and confirming a
non-zero exit. That is how the hyphen blind spot (#35) was found — the checker
that was supposed to catch a bug did not.

**4. Running the deliverable, not the working copy.** #46, #47 and #48 were
all found in the last few minutes, by unzipping the archive into an empty
directory and doing what the README says. Each had passed for hours in the
build directory — one on a leftover `openapi.json`, one on a `node_modules`
the lock file no longer describes, one on environment variables that were set
in the shell and nowhere else. #47 would have broken the Docker image build;
#48 was reporting "All suites ran" over a suite that could not sign in.
**A green check in the directory you built in is not evidence; it is a
cache.**

**5. Asking "what makes this invisible?" rather than "what is broken?"** The
counter that rolls back, the `var()` that applies nothing, the `Map.get` that
returns null, the migration nobody re-read. Every one of these bugs had a
mechanism that suppressed its own symptom, and the mechanism generalises where
the individual bug does not.
