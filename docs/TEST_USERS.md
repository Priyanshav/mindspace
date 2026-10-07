# Demo accounts

Seeded by `backend/src/main/resources/db/demo/`, which is in the Flyway
locations for the **dev and staging profiles only**. These accounts physically
cannot exist in production, even if somebody sets the wrong profile — the
production profile's `spring.flyway.locations` does not include the demo
directory.

The passwords are real Argon2id hashes of the strings below, committed on
purpose so that `docker compose up` gives you a working platform with no setup.

| Email | Password | Role | Who they are |
| --- | --- | --- | --- |
| `patient@mindspace.local` | `PatientDemo!2026` | `USER` | Priya — the ordinary user's view |
| `doctor@mindspace.local` | `DoctorDemo!2026` | `PSYCHIATRIST_VERIFIED` | Dr Amara Okafor — takes bookings |
| `moderator@mindspace.local` | `ModeratorDemo!2026` | `MODERATOR` | Marco — the moderation and safety queues |
| `admin@mindspace.local` | `AdminDemo!2026` | `SUPER_ADMIN` | Ana — reviews practitioner applications |

There is deliberately **no seeded `PSYCHIATRIST_PENDING` account**, because the
interesting thing about that role is the moment of applying. Sign up with
"I am a psychiatrist" ticked to create one, then approve it as Ana.

---

## What each account is set up to demonstrate

### Priya — `patient@mindspace.local`

- **Timezone `Asia/Kolkata`**, not UTC. Chosen so that the mood graph's
  "today" is genuinely a different date from the server's for much of the day.
  A bug where entry dates are stored in server time instead of the user's is
  invisible if every demo user is in UTC.
- **Mood entries for this week and last week, with Thursday deliberately
  missing.** The gap is the point: the weekly graph must draw a dashed hatched
  slot for a day with no check-in rather than closing the gap. An early version
  drew nothing at all and the graph looked fine — see
  [BUGS_FOUND.md](BUGS_FOUND.md) #41.
- **Shares her mood history with Dr Okafor.** Use this to see the practitioner
  side, then revoke it from Settings and watch the doctor's access disappear
  immediately.
- **One confirmed appointment, three days out.** Far enough away that the video
  join link is correctly withheld — it appears ten minutes before the start and
  is hidden again afterwards, because a Jitsi room is protected only by its
  name being unguessable.
- **Theme: Light.** Warm linen rather than white — the palettes were
  re-tuned to be low-saturation and warm, because a mental health product that
  looks clinical is working against itself.
- On the **Free** plan, so the assistant's 15-messages-a-day cap and the
  14-day mood history limit are both live. Upgrade her from
  `/app/billing` — in mock mode it activates immediately.

### Dr Amara Okafor — `doctor@mindspace.local`

- Username `dr_okafor`, verified, **accepting new patients**.
- **Availability Monday to Friday, 09:00–17:00, `Europe/Berlin`.** A different
  timezone from Priya's on purpose: booking crosses timezones, and the slot the
  patient sees must be the slot the practitioner meant.
- **€90 for 50 minutes.** The price is copied onto a booking when it is made,
  so changing the rate later cannot rewrite an existing appointment.
- Theme: Warm sand.

Sign in as her to see `/practice/diary`, `/practice/availability` and
`/practice/profile`, to confirm or decline Priya's booking, and to write a
clinical note. Then try to read that note as Ana — you cannot, and that is
the design. See [SECURITY.md](SECURITY.md#what-a-super_admin-cannot-do).

### Marco — `moderator@mindspace.local`

- Sees `/staff/moderation`, `/staff/safety` and `/staff/content`.
- **Cannot see practitioner applications** — that needs
  `psychiatrist:verification:decide`, which only Ana has.
- **Cannot read a clinical note or a mood entry.** `ModerationTargets.java` is
  a whitelist of `POST`, `COMMENT`, `CONTENT_ITEM` and `USER`, so a moderation
  action has no way to name clinical data as its target.
- Theme: Dark.

### Ana — `admin@mindspace.local`

- Reviews practitioner applications at `/staff/applications`, including the
  decrypted licence number. Every read of a licence number is audited.
- **Theme: High contrast** — set on the admin on purpose. The high-contrast
  theme is the accessibility theme, and it was the one that did not work: the
  Java enum called it `WARM_SAND` while the CSS called it `high-contrast`, so
  it could not be saved and anyone already on it browsed with **every colour
  variable resolving to empty**. Putting it on a seeded account means that
  regression cannot come back unnoticed. (`WARM_SAND` is now a real sixth
  theme with a palette of its own, added by `V23`, rather than a name the CSS
  never had.)
- **Still cannot read clinical notes, mood entries or assistant
  conversations.** Not "should not" — there is no permission for it, no
  override, and no break-glass path.

---

## Fixed UUIDs

The demo rows use fixed ids so that scripts and tests can reference them
without a lookup, and so a `psql` session is readable.

```
users
  d0000000-0000-4000-a000-000000000001   Ana        (SUPER_ADMIN)
  d0000000-0000-4000-a000-000000000002   Marco      (MODERATOR)
  d0000000-0000-4000-a000-000000000003   Dr Okafor  (PSYCHIATRIST_VERIFIED)
  d0000000-0000-4000-a000-000000000004   Priya      (USER)

psychiatrist_profiles
  d1000000-0000-4000-a000-000000000001   Dr Okafor's profile

appointments
  d2000000-0000-4000-a000-000000000001   Priya's confirmed session
```

---

## Things to try, in order

A tour that exercises the parts most likely to be broken.

1. **Sign in as Priya** and check in on the mood screen. Note that the graph
   moves and that Thursday still shows as a gap.
2. **Change the theme** from the switcher in the header — it is on every
   screen, signed in or not, rather than buried in Settings. Sign out, sign in
   again. The choice
   follows the account, not the browser — it is saved to
   `PATCH /api/users/me/settings`. Try **High contrast**: pure black on white.
3. **Post to the feed**, then report your own post. Sign in as **Marco** and
   act on it. Note the post row is soft-deleted rather than removed, and the
   flags and reports are closed.
4. **Type something that sounds like a crisis** into the assistant. Crisis
   resources appear in the same response, and a safety event lands in Marco's
   queue. The keyword list errs towards false positives on purpose.
5. **Book Dr Okafor** from `/app/psychiatrists`, then sign in as her and
   confirm it. Watch the join link stay hidden until close to the start time.
6. **Write a clinical note** as Dr Okafor, then try to read it as Ana.
7. **Upgrade Priya to Premium** at `/app/billing`. In mock mode it activates
   at once. Watch the assistant's daily cap disappear and the full mood history
   appear.
8. **Sign up as a practitioner** with the psychiatrist box ticked. Note that
   the new account can do almost nothing — 7 permissions — until Ana approves
   it at `/staff/applications`. Ana has to confirm explicitly that she checked
   the public register, because nothing automated does.

---

## Resetting

```bash
docker compose down -v && docker compose up
```

`-v` removes the volumes. Without it the old database survives and the
migrations have already run, so nothing is re-seeded.
