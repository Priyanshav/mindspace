/**
 * Pricing.
 *
 * The plans, the prices and the feature bullets all come from the API, which
 * reads them from the `plans` table. Nothing on this page is hardcoded.
 *
 * That is deliberate, and it is the fix for a real bug found during this
 * build: the seeded plan limits used different key names from the ones the
 * enforcement code read, so every paying customer silently received free-tier
 * limits while the pricing page cheerfully advertised the paid ones. A page
 * with its own copy of the feature list cannot be checked against reality.
 * This one can, because it shows exactly what the enforcement layer will do.
 */
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../lib/endpoints';
import { useAuth } from '../context/AuthContext';
import { LinkButton } from '../components/ui/Button';
import { SkeletonGroup, SkeletonText } from '../components/ui/Skeleton';
import type { PlanResponse } from '../lib/types';
import './PricingPage.css';
import { ThemeSwitcher } from '../components/ui/ThemeSwitcher';

/** "900" and "USD" -> "$9.00". Falls back to the code for anything unusual. */
function formatPrice(cents: number, currency: string): string {
  const symbols: Record<string, string> = { USD: '$', EUR: '€', GBP: '£', INR: '₹' };
  const symbol = symbols[currency] ?? `${currency} `;
  return `${symbol}${(cents / 100).toFixed(2)}`;
}

function intervalLabel(interval: string): string {
  if (interval === 'MONTH') return 'per month';
  if (interval === 'YEAR') return 'per year';
  return '';
}

export function PricingPage() {
  const { user } = useAuth();
  const [plans, setPlans] = useState<PlanResponse[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    // Anonymous, so this works before anybody signs up.
    api.billing.plans()
      .then(setPlans)
      .catch(() => { /* Handled by the empty render below. */ })
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="page page--narrow">
      {/* These pages have no navigation bar of their own, so the
          theme control gets its own row rather than being absent. */}
      <div className="page-toolbar">
        <Link to="/">← MindSpace</Link>
        <ThemeSwitcher />
      </div>

      <header className="page-header" style={{ textAlign: 'center' }}>
        <h1>Simple pricing</h1>
        <p className="page-header__subtitle" style={{ margin: '0 auto' }}>
          The free plan is genuinely usable, not a trial. Everything that
          matters for looking after yourself daily is on it.
        </p>
      </header>

      {loading ? (
        <SkeletonGroup label="Loading the plans">
          <div className="grid grid--cards">
            <div className="card"><SkeletonText lines={6} /></div>
            <div className="card"><SkeletonText lines={6} /></div>
          </div>
        </SkeletonGroup>
      ) : plans.length === 0 ? (
        <p className="muted">
          We could not load the plans just now. Please try again in a moment.
        </p>
      ) : (
        <div className="pricing">
          {plans.map((plan) => (
            <section
              className={`card pricing__plan ${plan.priceCents > 0 ? 'pricing__plan--featured' : ''}`}
              key={plan.code}
            >
              {plan.priceCents > 0 && (
                <span className="pricing__ribbon">Most people choose this</span>
              )}

              <h2 className="pricing__name">{plan.name}</h2>
              <p className="pricing__price">
                {plan.priceCents === 0 ? 'Free' : formatPrice(plan.priceCents, plan.currency)}
                {plan.priceCents > 0 && (
                  <span className="pricing__interval"> {intervalLabel(plan.interval)}</span>
                )}
              </p>
              <p className="pricing__description muted">{plan.description}</p>

              <ul className="pricing__features">
                {plan.features.map((feature) => (
                  <li key={feature}>
                    <span aria-hidden="true">✓</span> {feature}
                  </li>
                ))}
              </ul>

              <div className="pricing__action">
                {plan.current ? (
                  <p className="subtle">This is your current plan.</p>
                ) : user ? (
                  <LinkButton
                    to="/app/billing"
                    variant={plan.priceCents > 0 ? 'primary' : 'secondary'}
                    fullWidth
                  >
                    {plan.priceCents > 0 ? `Upgrade to ${plan.name}` : `Switch to ${plan.name}`}
                  </LinkButton>
                ) : (
                  <LinkButton
                    to="/signup"
                    variant={plan.priceCents > 0 ? 'primary' : 'secondary'}
                    fullWidth
                  >
                    Create an account
                  </LinkButton>
                )}
              </div>
            </section>
          ))}
        </div>
      )}

      <section className="card prose" style={{ marginTop: 'var(--space-8)' }}>
        <h2>Questions people actually ask</h2>

        <h3>What happens if I stop paying?</h3>
        <p>
          Nothing is deleted. You go back to the free plan and keep access to
          the most recent two weeks of history; the rest is still there and
          reappears if you subscribe again. A failed card does not lock you out
          straight away either - we keep your access while the payment is
          retried, because most failures are just an expired card.
        </p>

        <h3>Do psychiatrists pay to be listed?</h3>
        <p>
          Listing is free. A platform fee is taken from each completed
          appointment, and the percentage is shown to practitioners before they
          apply. Patients pay the price shown on the practitioner's profile,
          with nothing added at checkout.
        </p>

        <h3>Can I get my data out?</h3>
        <p>
          Yes, and you can delete it. Export is on the paid plan; deletion is
          on every plan, including free, because charging somebody to leave
          would be indefensible.
        </p>

        <h3>Is the assistant included?</h3>
        <p>
          Yes, with a daily message allowance on the free plan and no limit on
          Premium. It is a language model, not a clinician - see the{' '}
          <Link to="/terms">terms</Link>.
        </p>
      </section>
    </div>
  );
}
