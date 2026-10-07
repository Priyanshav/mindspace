package com.mindspace.billing;

import java.util.UUID;

/**
 * How money is taken.
 *
 * <p>An interface for the same reason as
 * {@link com.mindspace.common.ai.AiChatProvider} and
 * {@link com.mindspace.media.MediaStorageProvider}: local development must not
 * require an account with anybody, and the test suite must not depend on a
 * third party being up.
 *
 * <p>{@link MockPaymentProvider} is the default and takes no money.
 * {@link StripePaymentProvider} is the real one.
 */
public interface PaymentProvider {

    /**
     * Starts a checkout and returns where to send the user's browser.
     *
     * @param userId     who is subscribing; carried in metadata so the webhook
     *                   can be matched back to an account
     * @param plan       what they are buying
     * @param successUrl where the provider returns them on success
     * @param cancelUrl  where the provider returns them if they back out
     * @return an absolute URL to redirect to
     */
    String createCheckoutUrl(UUID userId, Plan plan, String successUrl, String cancelUrl);

    /**
     * Asks the provider to stop the subscription at the end of the paid period.
     *
     * <p>Not "cancel now". Somebody who cancels has paid until the end of the
     * month and keeps their access until then; cutting them off at the moment
     * they click would be taking money for nothing.
     */
    void cancelAtPeriodEnd(String providerSubscriptionId);

    /**
     * Verifies a webhook's signature and translates it.
     *
     * <p><b>This method must throw if the signature does not verify.</b> The
     * webhook endpoint is public - it has to be, because the caller is the
     * payment provider and not a signed-in user - so the signature is the only
     * thing standing between an attacker and a forged "payment succeeded".
     *
     * <p>An implementation must also check the signature <b>before</b> it
     * parses the body, and must not let a parse failure escape as anything
     * that could be mistaken for success. The real Stripe SDK parses first and
     * verifies second, which caught this code out once already; see
     * {@link StripePaymentProvider#verifyAndTranslate}.
     *
     * @param rawBody         the request body exactly as received, byte for
     *                        byte. Not re-serialised - see
     *                        {@link BillingController} for why that matters.
     * @param signatureHeader the provider's signature header
     * @return the translated event
     * @throws WebhookSignatureException     if the signature is missing or wrong
     * @throws WebhookNotVerifiableException if this instance has no secret to
     *                                       check the signature against
     */
    PaymentWebhookEvent verifyAndTranslate(String rawBody, String signatureHeader);

    /** Shown in the admin panel, so the live setup is never a guess. */
    String providerName();

    /** Whether this provider actually takes money. False for the mock. */
    boolean isLive();
}
