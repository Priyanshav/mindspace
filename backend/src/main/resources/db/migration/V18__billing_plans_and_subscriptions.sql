-- V18: Subscriptions and money.

CREATE TABLE plans (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code             varchar(30) NOT NULL,   -- FREE | PREMIUM | PSYCHIATRIST_LISTED
  name             varchar(80) NOT NULL,
  description      text,

  price_cents      integer NOT NULL DEFAULT 0,
  currency         varchar(3) NOT NULL DEFAULT 'USD',
  billing_interval varchar(10) NOT NULL DEFAULT 'MONTH',

  -- The price object in the billing provider (e.g. a Stripe price id).
  -- Null for the free plan, which has nothing to charge.
  provider_price_id varchar(120),

  -- The plan's limits, e.g.
  --   {"chatbotMessagesPerDay": 15, "moodHistoryWeeks": 2, "maxVideoSeconds": 60}
  --
  -- Kept as jsonb rather than columns so that adjusting a limit is a data
  -- change, not a migration plus a deploy. PlanGate reads these keys by name.
  features         jsonb NOT NULL DEFAULT '{}'::jsonb,

  is_active        boolean NOT NULL DEFAULT true,
  created_at       timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT plans_code_unique     UNIQUE (code),
  CONSTRAINT plans_interval_valid  CHECK (billing_interval IN ('MONTH', 'YEAR', 'NONE')),
  CONSTRAINT plans_price_sane      CHECK (price_cents >= 0)
);


-- A user's current subscription.
--
-- The important rule: the billing provider's webhooks are the source of truth
-- for "status", never the browser. A client saying "I paid, upgrade me" is
-- ignored. Checkout redirects the user to the provider, and the provider then
-- tells us what actually happened.
CREATE TABLE subscriptions (
  id                       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id                  uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  plan_id                  uuid NOT NULL REFERENCES plans(id) ON DELETE RESTRICT,

  provider                 varchar(20) NOT NULL DEFAULT 'STRIPE',
  provider_subscription_id varchar(120),
  provider_customer_id     varchar(120),

  status                   varchar(15) NOT NULL DEFAULT 'ACTIVE',
  current_period_start     timestamptz,
  current_period_end       timestamptz,
  cancel_at_period_end     boolean NOT NULL DEFAULT false,

  created_at               timestamptz NOT NULL DEFAULT now(),
  updated_at               timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT subscriptions_status_valid CHECK (
    status IN ('TRIALING', 'ACTIVE', 'PAST_DUE', 'CANCELED', 'INCOMPLETE')
  )
);

CREATE TRIGGER subscriptions_set_updated_at
  BEFORE UPDATE ON subscriptions
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- One active subscription per user. Cancelled rows stay for history, so the
-- constraint is a partial index rather than a plain UNIQUE.
CREATE UNIQUE INDEX idx_subscriptions_one_active_per_user
  ON subscriptions (user_id)
  WHERE status IN ('TRIALING', 'ACTIVE', 'PAST_DUE');

CREATE INDEX idx_subscriptions_provider_id ON subscriptions (provider_subscription_id);


-- Raw webhook deliveries.
--
-- provider_event_id is UNIQUE, and that single constraint is what makes
-- webhook handling safe. Payment providers retry deliveries, sometimes
-- several times, and will happily send the same event twice. Inserting here
-- first means a duplicate delivery hits a unique-violation and is skipped,
-- so we cannot grant two months of Premium for one payment.
CREATE TABLE billing_events (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  provider          varchar(20) NOT NULL DEFAULT 'STRIPE',
  provider_event_id varchar(120) NOT NULL,
  event_type        varchar(80) NOT NULL,
  payload           jsonb NOT NULL,

  received_at       timestamptz NOT NULL DEFAULT now(),
  processed_at      timestamptz,
  processing_error  text,

  CONSTRAINT billing_events_provider_event_unique UNIQUE (provider, provider_event_id)
);

CREATE INDEX idx_billing_events_unprocessed
  ON billing_events (received_at)
  WHERE processed_at IS NULL;


CREATE TABLE invoices (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id             uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  provider_invoice_id varchar(120) NOT NULL,

  amount_cents        integer NOT NULL,
  currency            varchar(3) NOT NULL DEFAULT 'USD',
  status              varchar(15) NOT NULL,
  paid_at             timestamptz,
  created_at          timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT invoices_provider_unique UNIQUE (provider_invoice_id),
  CONSTRAINT invoices_status_valid CHECK (status IN ('DRAFT', 'OPEN', 'PAID', 'VOID', 'UNCOLLECTIBLE'))
);

CREATE INDEX idx_invoices_user ON invoices (user_id, created_at DESC);


-- What the platform earned from a completed appointment, and what the
-- practitioner is owed.
--
-- This table RECORDS the split; it does not move money. Automated payouts mean
-- know-your-customer checks, bank details, and payout reversals, which is a
-- large product on its own. Recording the amounts and paying practitioners
-- manually at first is the deliberately simple starting point.
CREATE TABLE appointment_payouts (
  id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  appointment_id          uuid NOT NULL REFERENCES appointments(id) ON DELETE RESTRICT,
  psychiatrist_profile_id uuid NOT NULL REFERENCES psychiatrist_profiles(id) ON DELETE RESTRICT,

  gross_cents             integer NOT NULL,
  platform_fee_cents      integer NOT NULL,
  net_cents               integer NOT NULL,
  currency                varchar(3) NOT NULL DEFAULT 'USD',

  status                  varchar(15) NOT NULL DEFAULT 'PENDING',
  paid_at                 timestamptz,
  created_at              timestamptz NOT NULL DEFAULT now(),

  CONSTRAINT appointment_payouts_one_per_appointment UNIQUE (appointment_id),
  CONSTRAINT appointment_payouts_status_valid CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
  -- The split must always add up. Cheap to check, and it catches any future
  -- change to the fee calculation that forgets to keep the arithmetic honest.
  CONSTRAINT appointment_payouts_adds_up CHECK (gross_cents = platform_fee_cents + net_cents),
  CONSTRAINT appointment_payouts_amounts_sane CHECK (
    gross_cents >= 0 AND platform_fee_cents >= 0 AND net_cents >= 0
  )
);

CREATE INDEX idx_appointment_payouts_psychiatrist
  ON appointment_payouts (psychiatrist_profile_id, created_at DESC);
