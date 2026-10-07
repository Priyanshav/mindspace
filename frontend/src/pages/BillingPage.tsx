/**
 * Plan and billing.
 *
 * TWO THINGS WORTH KNOWING ABOUT THIS PAGE
 *
 * 1. It shows `paymentsAreLive`. When the platform is in mock payment mode
 *    this page says so, loudly. A test subscription that looks exactly like a
 *    real one is how people ship a broken checkout.
 *
 * 2. Returning from the payment provider does NOT grant anything. This page
 *    re-reads the subscription from the API, which only changes when the
 *    provider's signed webhook arrives. If the redirect granted access,
 *    typing the success URL would be a free subscription - and the happy path
 *    would look identical, so nobody would notice.
 */
import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ApiError } from '../lib/api';
import api from '../lib/endpoints';
import { formatShortDate } from '../lib/dates';
import { useAuth } from '../context/AuthContext';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Modal } from '../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type { InvoiceResponse, PlanResponse, SubscriptionResponse } from '../lib/types';
import { formatMoney } from './PsychiatristsPage';

export function BillingPage() {
  const { show } = useToast();
  const { refreshUser } = useAuth();
  const [searchParams] = useSearchParams();

  const [subscription, setSubscription] = useState<SubscriptionResponse | null>(null);
  const [plans, setPlans] = useState<PlanResponse[]>([]);
  const [invoices, setInvoices] = useState<InvoiceResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [working, setWorking] = useState(false);
  const [confirmCancel, setConfirmCancel] = useState(false);

  const load = useCallback(async () => {
    const [subscriptionResult, plansResult, invoicesResult] = await Promise.allSettled([
      api.billing.subscription(),
      api.billing.plans(),
      api.billing.invoices(),
    ]);
    if (subscriptionResult.status === 'fulfilled') setSubscription(subscriptionResult.value);
    if (plansResult.status === 'fulfilled') setPlans(plansResult.value);
    if (invoicesResult.status === 'fulfilled') setInvoices(invoicesResult.value);
    setLoading(false);
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  /* Coming back from the provider. The message is carefully worded: it
     confirms the payment was submitted, not that access has been granted,
     because the webhook may not have landed yet. */
  const returnedFromCheckout = searchParams.get('checkout') === 'success';

  async function upgrade(planCode: string) {
    setWorking(true);
    try {
      const result = await api.billing.startCheckout(planCode);
      if (result.checkoutUrl) {
        // Leaving the app for the provider's hosted page. A full navigation
        // rather than a new tab, so the return redirect lands back here.
        window.location.href = result.checkoutUrl;
        return;
      }
      // Mock mode returns no URL and activates immediately.
      await load();
      await refreshUser();
      show('Plan changed.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not start that.', 'danger');
    } finally {
      setWorking(false);
    }
  }

  async function cancel() {
    setWorking(true);
    try {
      const updated = await api.billing.cancel();
      setSubscription(updated);
      setConfirmCancel(false);
      show('Your plan will end at the end of the period you have paid for.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not cancel that.', 'danger');
    } finally {
      setWorking(false);
    }
  }

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <h1>Plan and billing</h1>
      </header>

      {/* Mock mode warning. Visible to the user, not just in a log. */}
      {subscription && !subscription.paymentsAreLive && (
        <div className="card" style={{
          borderColor: 'var(--warning)',
          background: 'var(--warning-subtle)',
          marginBottom: 'var(--space-5)',
        }}>
          <p><strong>Payments are in test mode.</strong></p>
          <p className="muted" style={{ marginTop: 'var(--space-2)' }}>
            No card will be charged and no real subscription is created. Plan
            changes take effect immediately for testing.
          </p>
        </div>
      )}

      {returnedFromCheckout && (
        <div className="card" style={{
          borderColor: 'var(--success)',
          background: 'var(--success-subtle)',
          marginBottom: 'var(--space-5)',
        }}>
          <p><strong>Thank you.</strong></p>
          <p className="muted" style={{ marginTop: 'var(--space-2)' }}>
            Your payment has gone to our provider. Your plan updates as soon as
            they confirm it, usually within a few seconds - reload this page if
            it still says otherwise.
          </p>
        </div>
      )}

      {loading ? (
        <SkeletonGroup label="Loading your plan">
          <div className="card"><SkeletonText lines={4} /></div>
        </SkeletonGroup>
      ) : (
        <div className="stack stack--loose">
          <section className="card">
            <div className="row row--between row--wrap">
              <div>
                <h2>{subscription?.planName ?? 'Free'}</h2>
                <p className="muted" style={{ marginTop: 'var(--space-2)' }}>
                  {subscription?.statusMessage}
                </p>
              </div>
              {subscription && <Badge tone="accent">{subscription.status}</Badge>}
            </div>

            {subscription?.currentPeriodEnd && (
              <p className="subtle" style={{ marginTop: 'var(--space-4)' }}>
                {subscription.cancelAtPeriodEnd
                  ? `Ends ${formatShortDate(subscription.currentPeriodEnd.slice(0, 10))}.`
                  : `Renews ${formatShortDate(subscription.currentPeriodEnd.slice(0, 10))}.`}
              </p>
            )}

            {subscription
              && subscription.planCode !== 'FREE'
              && !subscription.cancelAtPeriodEnd && (
              <Button
                variant="quiet"
                size="sm"
                onClick={() => setConfirmCancel(true)}
                style={{ marginTop: 'var(--space-4)' }}
              >
                Cancel my plan
              </Button>
            )}
          </section>

          <section>
            <h2 style={{ marginBottom: 'var(--space-4)' }}>Plans</h2>
            <div className="grid grid--cards">
              {plans.map((plan) => (
                <div className="card" key={plan.code}>
                  <div className="row row--between">
                    <h3>{plan.name}</h3>
                    {plan.current && <Badge tone="success">Current</Badge>}
                  </div>
                  <p style={{
                    fontSize: 'var(--text-2xl)',
                    fontWeight: 700,
                    margin: 'var(--space-3) 0',
                  }}>
                    {plan.priceCents === 0
                      ? 'Free'
                      : formatMoney(plan.priceCents, plan.currency)}
                    {plan.interval === 'MONTH' && (
                      <span style={{ fontSize: 'var(--text-sm)', fontWeight: 500 }}> / month</span>
                    )}
                  </p>
                  <ul style={{ listStyle: 'none', padding: 0, display: 'grid', gap: 'var(--space-2)' }}>
                    {plan.features.map((feature) => (
                      <li key={feature} className="muted" style={{ fontSize: 'var(--text-sm)' }}>
                        <span aria-hidden="true">✓ </span>{feature}
                      </li>
                    ))}
                  </ul>
                  {/* Derived, not sent: the API has no `purchasable` flag.
                      A free plan cannot be checked out - the backend answers
                      PLAN_NOT_PURCHASABLE - so a button for it would only
                      ever produce an error. */}
                  {!plan.current && plan.priceCents > 0 && (
                    <Button
                      fullWidth
                      loading={working}
                      onClick={() => void upgrade(plan.code)}
                      style={{ marginTop: 'var(--space-5)' }}
                    >
                      Switch to {plan.name}
                    </Button>
                  )}
                </div>
              ))}
            </div>
          </section>

          {invoices.length > 0 && (
            <section className="card card--flush">
              <h2 style={{ padding: 'var(--space-5) var(--space-5) 0' }}>Receipts</h2>
              <table className="table" style={{ marginTop: 'var(--space-4)' }}>
                <thead>
                  <tr>
                    <th scope="col">Date</th>
                    <th scope="col">Amount</th>
                    <th scope="col">Status</th>
                  </tr>
                </thead>
                <tbody>
                  {invoices.map((invoice) => (
                    <tr key={`${invoice.createdAt}-${invoice.amountCents}`}>
                      <td>{formatShortDate(invoice.createdAt.slice(0, 10))}</td>
                      <td>{formatMoney(invoice.amountCents, invoice.currency)}</td>
                      <td>{invoice.status}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
          )}

          <p className="subtle">
            Prices and what each plan includes are also on the{' '}
            <Link to="/pricing">pricing page</Link>. Both read the same values
            the app enforces, so they cannot disagree.
          </p>
        </div>
      )}

      <Modal
        open={confirmCancel}
        onClose={() => setConfirmCancel(false)}
        title="Cancel your plan?"
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmCancel(false)}>
              Keep my plan
            </Button>
            <Button variant="danger" loading={working} onClick={() => void cancel()}>
              Cancel it
            </Button>
          </>
        }
      >
        <p>
          You keep everything you are paying for until the end of the current
          period. Nothing is deleted - after that you go back to the free plan,
          which keeps the most recent two weeks of history visible. The rest
          stays where it is and comes back if you subscribe again.
        </p>
      </Modal>
    </div>
  );
}
