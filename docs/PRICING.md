# Plans and pricing

Three plans. Two are for people using the platform; one is how practitioners
get listed.

The numbers here are the ones in `V21__reference_roles_permissions_plans.sql`.
If they disagree with that file, the migration is right and this document is
stale.

---

## The plans

| | **Free** | **Premium** | **Practitioner listing** |
| --- | --- | --- | --- |
| Price | $0 | **$9 / month** | $0 + 15% of each completed appointment |
| Who it is for | Everyone | People who want their full history | Verified psychiatrists |
| Daily mood check-ins | **Unlimited** | Unlimited | Unlimited |
| Mood history visible | Last **14 days** | **Everything, forever** | Everything |
| Support assistant | **15 messages a day** | **Unlimited** | Unlimited |
| Social feed | Full access | Full access | Full access |
| Guided exercises | Full access | Full access | Full access |
| Video & music library | Browse and play | Browse and play | Browse and play |
| Uploads to the library | — | **20** | 50 |
| Priority booking | — | **Yes** | — |
| Export your data | — | **Yes** | Yes |
| Appear in search | — | — | **Yes**, once verified |

Purchasable plan codes: `FREE`, `PREMIUM`. `PSYCHIATRIST_LISTED` is **not
purchasable** — attempting to check out on it returns
`PLAN_NOT_PURCHASABLE`. It is attached automatically when an application is
approved, because the thing that grants it is a human verifying a licence, not
a payment.

---

## Why these lines and not others

The decisions worth defending, because on a mental health product some of the
obvious monetisation choices are indefensible.

**Mood check-ins are unlimited on every plan, including Free.** Charging
someone for the ability to record how they feel today would be indefensible.
The paid feature is *seeing the long history*, which is a genuinely different
thing: the daily act of checking in is the part with clinical value, and the
year-long chart is the part with product value.

`PlanGate.moodHistoryDayLimit` carries this reasoning in a comment so nobody
"optimises" it later.

**The assistant is capped, not gated.** Fifteen messages a day on Free, rather
than Premium-only. Somebody having a bad night at 3am should not hit a paywall
in the middle of a conversation. Fifteen is enough for a real conversation and
low enough that it is not a free language-model API.

**Crisis resources are never gated, and are available signed out.**
`GET /api/support/crisis-resources` is public. A paywall in front of a helpline
number would be an unforgivable thing to ship.

**Practitioners are not charged to be listed.** A verified psychiatrist with no
patients yet pays nothing. The platform takes its fee only from appointments
that actually happened, so the incentives point the same way: we earn when a
patient is seen.

**No annual plan.** One price, one interval. An annual discount on a mental
health subscription is a commitment asked of someone at the point they are
least able to judge whether they will want it in eight months.

---

## The 15% platform fee

Applied to each **completed** appointment. On a €90 session: €13.50 to the
platform, €76.50 to the practitioner.

Charged on completion, not on booking, so a cancelled or rejected session costs
the practitioner nothing.

**No money moves automatically.** The platform records what is owed and the fee
on each completed appointment. There is no payout integration — somebody pays
practitioners by hand, from that record. This is listed in the
[README](../README.md#not-built-yet) and it is a launch blocker for taking real
bookings.

---

## How limits are enforced

The mechanism matters here, because this is where the most expensive bug in the
project's history lived.

Limits live in a `jsonb` `features` column on the `plans` table. `PlanGate`
reads them by key:

```java
int limit = planFeatures.limit(PlanFeatures.CHATBOT_DAILY_MESSAGES, 0);
```

**`-1` means unlimited.** A sentinel rather than `null`, so every limit has a
value and `PlanGate` has one rule — "if it is -1, allow; otherwise compare" —
instead of a null check at every lookup.

### The bug this design invites

The seed migration wrote `chatbotMessagesPerDay`. The Java constant read
`chatbotDailyMessages`.

Nothing failed. `limit()` did not find its key, fell back to the restrictive
default, and **every paying Premium customer silently received the Free tier's
limits.** No exception, no log line, no failing test. Someone paying $9 a month
would have hit a 15-message cap and had no idea why.

Two things now prevent it:

1. **`PlanFeatureKeyValidator`** runs at startup, reads every seeded plan's
   feature keys, and compares them against `PlanFeatures.KNOWN_KEYS`. An
   unrecognised key **stops the application from starting**. Logged on every
   boot:
   `Plan limits check: all plan feature keys are recognised.`
2. **`scripts/check-contract-drift.py`** compares the Java constants against
   the keys in the migration's `jsonb` literals, in CI, before anything is
   deployed.

The general lesson, which applies well beyond pricing: **a string that has to
match in two places, with nothing checking, will eventually not match.** This
project shipped that same mistake four times — plan keys, config keys,
permission strings and theme names. Two of them were silent and expensive.

### The feature keys

| Key | Type | Free | Premium | Practitioner |
| --- | --- | --- | --- | --- |
| `chatbotDailyMessages` | limit | 15 | -1 | -1 |
| `moodHistoryDays` | limit | 14 | -1 | -1 |
| `contentUploads` | limit | 0 | 20 | 50 |
| `exerciseLibraryFull` | flag | false | true | true |
| `priorityBooking` | flag | false | true | false |
| `exportData` | flag | false | true | true |
| `platformFeePercent` | limit | — | — | 15 |

Adding a key means adding it to `PlanFeatures.KNOWN_KEYS` **and** to the seed
migration. Get one and not the other and the application will not start, which
is the intended outcome.

---

## Changing a plan's price or limits

Prices and limits are **data**, not code. Change them with a new forward-only
migration:

```sql
-- V23__raise_premium_upload_limit.sql
UPDATE plans
   SET features = features || '{"contentUploads": 30}'::jsonb
 WHERE code = 'PREMIUM';
```

Never edit `V21`. Flyway checksums migrations, and editing one that has already
run breaks every environment that applied it.

**Changing the price in this table does not change what anyone is charged.**
The payment provider holds the real price. Changing one and not the other means
the platform advertises $12 and bills $9, or the reverse. Update the provider's
price object first, then the database. Existing subscribers keep the price they
signed up at, which is the provider's behaviour and the right one.

---

## What happens on upgrade, downgrade and cancellation

**Upgrade** — checkout on the provider's hosted page. The platform grants
nothing until the **signed webhook** arrives. The redirect back grants nothing:
if it did, typing the success URL would be a free subscription. See
[SECURITY.md](SECURITY.md#payment-webhooks).

**Cancellation** — sets `cancelAtPeriodEnd`. The subscriber keeps everything
until the end of the period they already paid for. No pro-rata refund, no
immediate cut-off.

**When Premium lapses** — the account returns to the Free plan's limits.
**Nothing is deleted.** Mood entries older than 14 days stop being *visible*;
they are still there and reappear in full the moment the subscription is
renewed. Deleting someone's mood history because their card expired would be
indefensible.

There is one thing to be careful about here: the same reasoning has to apply to
uploads. A Premium user with 18 uploads who lapses to Free (limit 0) keeps all
18 — they simply cannot add more. `PlanGate` compares against the count *at the
time of upload*, not retroactively.

---

## Mock mode

With no `STRIPE_SECRET_KEY`, billing runs a mock provider:

- `POST /api/billing/checkout` returns a URL that points straight back at the
  app with `?checkout=success&mock=true`, and activates the subscription
  immediately.
- The webhook endpoint returns **503**, not 200. Answering 200 while granting
  nothing would look like success to a real provider and would stop its
  retries.
- Every response carries `paymentsAreLive: false`, so the UI can say so rather
  than implying a real charge.

`BillingConfiguration` refuses to start if `STRIPE_SECRET_KEY` is set without
`STRIPE_WEBHOOK_SECRET`. A secret key with no webhook secret means checkout
works and the platform never learns whether anybody paid, which is worse than
no payments at all.
