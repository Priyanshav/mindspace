# Launch checklist

What must be true before a real person with a real mental health problem signs
up.

Organised by consequence, not by effort. The blockers are blockers because
getting them wrong harms someone or breaks the law — not because they are
difficult.

Every unchecked box below is honest. Nothing here is marked done that is not
done.

---

## Blockers — do not open signups until these are true

### Legal

- [ ] **Terms of Service written by a lawyer.** The current page is placeholder
      text with a visible draft warning. `TermsPage.tsx` lists the specific
      gaps.
- [ ] **Privacy Policy written by a lawyer**, covering health data
      specifically.
- [ ] **Establish the GDPR Article 9 basis** for processing health data.
      Ordinary consent is usually not enough for special-category data, and
      "the user typed it in" is not a lawful basis by itself. This is the
      single most likely thing to be wrong.
- [ ] **Name the data controller.** Who is legally responsible: the platform,
      or each practitioner, or both jointly? This changes who answers a subject
      access request and who is liable for a breach. It cannot be left
      ambiguous.
- [ ] **Assess whether this is a regulated medical device.** Mood tracking with
      "insights" plus an AI assistant that discusses mental health is close to
      the line under the EU MDR and the UK equivalent. Get an opinion in
      writing. The answer may be no; the absence of an answer is the risk.
- [ ] **Decide practitioner liability.** If a psychiatrist gives harmful advice
      through this platform, who is responsible? Write it into the practitioner
      terms.
- [ ] **Data Processing Agreements** with every subprocessor: the hosting
      provider, the object storage provider, the AI provider, the payment
      provider, the video provider.
- [ ] **Confirm data residency** matches what the privacy policy says. An EU
      database with a US media bucket is still data in a US bucket.
- [ ] **HIPAA assessment** if this will ever be used in the United States. It
      is not HIPAA-compliant today and no BAA has been signed with anyone.

### Safety

- [ ] **Dial every crisis helpline number.** They are in `CrisisResources`
      (backend) and `FALLBACK_RESOURCES` (frontend). **A human must call each
      one and confirm it connects to a real service in the right country.** A
      wrong crisis number is worse than no crisis number: someone in the worst
      moment of their life will call it.
- [ ] **Name an owner for the helpline list, with a quarterly re-check in their
      calendar.** Numbers change. This list will rot silently.
- [ ] **Decide who monitors the safety queue, and how fast.** The platform
      flags crisis language and raises a safety event. Today nothing guarantees
      a human looks at it. A queue nobody watches is worse than no queue,
      because the flag creates the appearance of care.
- [ ] **Write the escalation procedure.** What does a moderator actually *do*
      when a safety event says someone may be about to hurt themselves? Who do
      they contact? What are they allowed to disclose, and to whom? A moderator
      facing this at 3am needs a written answer, not their own judgement.
- [ ] **Have a clinician review the crisis keyword list.** It was written by
      engineers. It errs towards false positives on purpose, which is the right
      direction, but the specific words need someone qualified.
- [ ] **Review the AI assistant's system prompt with a clinician.** It is
      instructed to direct anyone in crisis to real help and not to act as a
      therapist. Someone qualified should read exactly what it is told.

### Security

- [ ] **Enable MFA for every `SUPER_ADMIN` account.** Not implemented. An admin
      account is compromised by a password alone today, and an admin can approve
      practitioners.
- [ ] **`FIELD_ENCRYPTION_KEY` generated once, stored outside the hosting
      provider, and its loss consequences understood by more than one person.**
      There is no key rotation. Losing it loses every clinical note
      permanently. See [SECURITY.md](SECURITY.md#key-management).
- [ ] **Test a database restore.** Into a scratch database, then sign in. An
      untested backup is a hope.
- [ ] **Confirm the backup schedule exists** — Render's free Postgres tier does
      not take backups.
- [ ] **Run `verify-webhook-security.py` against the deployed webhook.** Not
      against localhost. A forged webhook returning 200 is a free subscription,
      and this endpoint did exactly that once.
- [ ] **Replace `security@example.com`** in SECURITY.md with a real, monitored
      address.
- [ ] **Get a penetration test.** Nobody hostile has looked at this.
- [ ] **Turn on dependency scanning.** No Dependabot, no `npm audit` gate, no
      OWASP dependency-check.

### Function

- [ ] **Wire up a real email provider.** `LoggingMailProvider` is the only
      implementation. Password reset and email verification links are written
      to the application log and delivered to nobody. **A user who forgets
      their password today cannot recover their account.** This alone blocks
      signups.
- [ ] **Build self-service account deletion.** The permission
      `account:delete:own` exists; the flow does not. The settings screen says
      deletion is by request. For health data under GDPR this is a legal
      exposure, not a missing nicety.
- [ ] **Replace public Jitsi with self-hosted Jitsi plus JWT auth**, or a
      provider who will sign a DPA. A public room is protected only by its name
      being unguessable. Anyone with the name can join a therapy session.
- [ ] **Decide how practitioners get paid.** Completed appointments record what
      is owed and the 15% fee. No money moves. Somebody has to pay them.

---

## Should be true — not blockers, but you will regret skipping them

### Operations

- [ ] **Uptime monitoring** that calls `/actuator/health` and alerts a human.
      Ten minutes of work; the difference between knowing and being told by a
      user.
- [ ] **Error tracking.** Sentry is in the design and no DSN is configured.
      Errors go to the application log, which means nobody is told.
- [ ] **Log aggregation and a retention decision.** Render keeps a rolling
      window. Note that debug-level logs include request paths, and a path can
      name the practitioner a patient is viewing — so log retention is a
      privacy decision.
- [ ] **An on-call arrangement**, even if it is one person with their phone on.
- [ ] **A staging environment.** The profile exists (`application-staging.yml`)
      and `render.yaml` does not create one.
- [ ] **A written incident response plan**, including the 72-hour GDPR breach
      notification clock.

### Content and moderation

- [ ] **Publish real content to the library.** It ships with one seeded item.
- [ ] **Have a clinician review the guided exercises.**
- [ ] **Write the moderation policy** the moderators are meant to apply, and
      publish the parts users need to know.
- [ ] **Decide the appeals process** for a removed post or a rejected
      practitioner application. The rejection reason is recorded and shown; the
      route to challenge it does not exist.
- [ ] **Set a data retention policy.** Mood entries currently live forever. How
      long *should* they? Say so in the privacy policy.

### Product

- [ ] **Accessibility audit** with a screen reader and keyboard-only
      navigation. The high-contrast theme exists and `reducedMotion` is
      respected; nobody has tested this with assistive technology.
- [ ] **Load test.** No idea what this handles.
- [ ] **Real device testing.** Verified in desktop Chromium at several
      viewports. Not on an actual phone.
- [ ] **Add UI for saving posts and following people.** Both endpoints work and
      are tested; no button calls them.
- [ ] **Validate report reason codes server-side.** The list lives only in
      `FeedPage.tsx`.
- [ ] **Write JUnit tests.** `backend/src/test` is empty. The API suite and
      browser checks cover the behaviour well, but there is no fast feedback on
      a single function.

---

## Already done

Not padding — this is the part you do not have to redo, and knowing which
protections exist changes where you spend the remaining effort.

- [x] Argon2id password hashing; passwords never logged or returned
- [x] 15-minute access tokens, 30-day rotating single-use refresh tokens
- [x] Refresh-token reuse revokes the whole token family
- [x] Account lockout after 5 failed attempts, committed in its own
      transaction so a rollback cannot undo it
- [x] Sign-in and password reset do not reveal whether an account exists
- [x] 47 permissions in a database table; every endpoint names a permission,
      never a role
- [x] Clinical notes, assistant messages and licence numbers encrypted at rest
      with AES-256-GCM
- [x] **No administrator can read a clinical note, a mood entry or an assistant
      conversation** — no permission, no override, no break-glass path
- [x] Moderation targets are a whitelist, so moderation tooling cannot reach
      clinical data even by mistake
- [x] Clinical note reads are logged and shown to the note's author
- [x] Payment webhook verifies the signature *before* parsing; forged
      signatures rejected; 11 automated checks
- [x] Checkout redirect grants nothing — only the signed webhook does
- [x] Rate limiting on sign-in, signup, password reset, the assistant and
      uploads
- [x] Audit log of every privileged action, with no foreign keys so it cannot
      be broken by a missing or deleted user
- [x] Crisis language detection on posts, comments and assistant messages, with
      resources shown in the same response
- [x] Crisis resources are public and never gated by a plan
- [x] Mood check-ins unlimited on every plan, including Free
- [x] Plan feature keys validated at startup — the application refuses to boot
      on an unrecognised key
- [x] CSP with `script-src 'self'`, HSTS, `frame-ancestors 'none'`
- [x] API documentation disabled in production
- [x] No stack traces to clients
- [x] Uploads: size cap, per-plan count, content-type sniffed from the bytes,
      signed expiring URLs
- [x] Demo accounts cannot exist in production
- [x] All 26 screens verified in a real browser as all 5 roles, with zero
      console errors and zero 4xx
- [x] All 6 themes verified to define all 58 colour properties
- [x] Five static contract checks in CI, each proven to fail when the bug it
      guards is reintroduced

---

## The one-paragraph version

**The launch blockers are email, legal, and the crisis helpline numbers.**
Without real email nobody can recover an account. Without a lawyer the platform
is processing special-category health data on an unestablished legal basis.
Without a human dialling every crisis number, the most important feature in the
product might not work. Everything else on the blocker list is real, but those
three are the ones where shipping anyway means someone gets hurt or something
gets sued.
