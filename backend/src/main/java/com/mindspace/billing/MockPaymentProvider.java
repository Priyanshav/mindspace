package com.mindspace.billing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * A payment provider that takes no money. The default for local development.
 *
 * <p>Same reasoning as {@link com.mindspace.common.ai.MockAiChatProvider}: a
 * fresh checkout must be able to exercise the whole subscription flow without
 * a Stripe account, and the tests must not depend on Stripe being up.
 *
 * <h2>How it fakes a payment, and why that is safe</h2>
 *
 * <p>{@link #createCheckoutUrl} does not send the user anywhere real. It builds
 * a URL back to the frontend carrying a signed-looking marker, and the caller
 * ({@link BillingService}) activates the subscription immediately when this
 * provider is live.
 *
 * <p>That is obviously unacceptable in production, so it cannot reach
 * production: {@link BillingConfiguration} refuses to start under the prod
 * profile unless real Stripe keys are configured. Same pattern as the storage
 * provider - the dangerous default is impossible rather than merely
 * discouraged.
 *
 * <p>Every method logs at WARN. Nobody should be able to run this by accident
 * and wonder why the money never arrived.
 */
public class MockPaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(MockPaymentProvider.class);

    @Override
    public String createCheckoutUrl(UUID userId, Plan plan, String successUrl, String cancelUrl) {

        log.warn("MOCK PAYMENTS: pretending user {} subscribed to {} without taking any money.",
                userId, plan.getCode());

        // The success URL, with a marker so the frontend can show "this was a
        // test payment" rather than a real receipt.
        String separator = successUrl.contains("?") ? "&" : "?";
        return successUrl + separator + "mock=true";
    }

    @Override
    public void cancelAtPeriodEnd(String providerSubscriptionId) {
        log.warn("MOCK PAYMENTS: pretending to cancel subscription {}", providerSubscriptionId);
    }

    @Override
    public PaymentWebhookEvent verifyAndTranslate(String rawBody, String signatureHeader) {
        // Refuses rather than accepting anything. If a webhook arrives while
        // the mock is live, something is misconfigured, and quietly trusting
        // an unverified body would be the worst possible response.
        throw new WebhookNotVerifiableException(
                "A billing webhook arrived but payments are in mock mode. "
                        + "Configure STRIPE_SECRET_KEY and STRIPE_WEBHOOK_SECRET.");
    }

    @Override
    public String providerName() {
        return "Mock (no payments are taken)";
    }

    @Override
    public boolean isLive() {
        return false;
    }

    /**
     * The period a mock subscription runs for.
     *
     * <p>Thirty days, so the "renews on" date in the UI shows something
     * plausible rather than being blank or in 1970.
     */
    public static Instant mockPeriodEnd() {
        return Instant.now().plus(30, ChronoUnit.DAYS);
    }
}
