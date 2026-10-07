package com.mindspace.billing;

import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.Invoice;
import com.stripe.model.Subscription;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Subscriptions through Stripe.
 *
 * <h2>The rule that makes this safe: the browser never says what happened</h2>
 *
 * <p>Checkout sends the user to Stripe. Stripe then tells <em>us</em>, over a
 * signed webhook, whether they paid. The browser's return to the success URL is
 * treated as nothing more than navigation.
 *
 * <p>That distinction is the whole security model of online payment. If the
 * success redirect granted access, anybody could type the success URL and get
 * Premium for nothing. It is a mistake that is easy to make because the happy
 * path looks identical either way.
 *
 * <h2>Why the user id travels in metadata</h2>
 *
 * <p>A webhook arrives with Stripe's ids, not ours. Matching it back to an
 * account by email would break the moment somebody pays with a different
 * address from the one they signed up with, which is extremely common - people
 * pay with a work card or a partner's PayPal. So our user id is attached to the
 * checkout session as metadata and Stripe hands it back on every related event.
 */
public class StripePaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentProvider.class);

    /** The metadata key carrying our own user id through Stripe and back. */
    static final String METADATA_USER_ID = "mindspace_user_id";

    /** The metadata key carrying the plan code. */
    static final String METADATA_PLAN_CODE = "mindspace_plan_code";

    /**
     * How old a signed webhook may be, in seconds.
     *
     * <p>Stripe signs a timestamp along with the body, and rejecting anything
     * older than this is what stops somebody replaying a request they captured
     * earlier. Five minutes is Stripe's own default: long enough to survive a
     * slow deploy or a clock a little out of step, short enough that a
     * captured "invoice.paid" is useless by the time it is stolen.
     *
     * <p>Stated explicitly rather than left to the SDK default so that raising
     * it is a visible decision. Raising it weakens replay protection.
     */
    private static final long SIGNATURE_TOLERANCE_SECONDS = 300;

    private final StripeClient stripe;
    private final String webhookSecret;

    public StripePaymentProvider(String secretKey, String webhookSecret) {
        this.stripe = StripeClient.builder().setApiKey(secretKey).build();
        this.webhookSecret = webhookSecret;
        log.info("Stripe payments are live.");
    }

    // -----------------------------------------------------------------------
    // Checkout
    // -----------------------------------------------------------------------

    @Override
    public String createCheckoutUrl(UUID userId, Plan plan, String successUrl, String cancelUrl) {

        if (plan.getProviderPriceId() == null || plan.getProviderPriceId().isBlank()) {
            // A configuration problem, not a user problem. Caught here with a
            // clear message rather than sending Stripe a request it will
            // reject with something less helpful.
            throw new IllegalStateException("Plan " + plan.getCode()
                    + " has no Stripe price id. Set plans.provider_price_id.");
        }

        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setPrice(plan.getProviderPriceId())
                        .setQuantity(1L)
                        .build())
                // On the session, so the completed-checkout event carries it...
                .putMetadata(METADATA_USER_ID, userId.toString())
                .putMetadata(METADATA_PLAN_CODE, plan.getCode())
                // ...and on the subscription, so every later renewal and
                // cancellation event carries it too. Setting it only on the
                // session means the first payment can be matched to a user and
                // next month's renewal cannot.
                .setSubscriptionData(SessionCreateParams.SubscriptionData.builder()
                        .putMetadata(METADATA_USER_ID, userId.toString())
                        .putMetadata(METADATA_PLAN_CODE, plan.getCode())
                        .build())
                .build();

        try {
            return stripe.checkout().sessions().create(params).getUrl();
        } catch (Exception ex) {
            // Never includes the Stripe exception text in a user-facing
            // message: it can contain account identifiers and internal detail.
            log.error("Could not create a Stripe checkout session for user {}", userId, ex);
            throw new IllegalStateException("Could not start checkout", ex);
        }
    }

    @Override
    public void cancelAtPeriodEnd(String providerSubscriptionId) {
        try {
            stripe.subscriptions().update(providerSubscriptionId,
                    com.stripe.param.SubscriptionUpdateParams.builder()
                            .setCancelAtPeriodEnd(true)
                            .build());
        } catch (Exception ex) {
            log.error("Could not set cancel-at-period-end on {}", providerSubscriptionId, ex);
            throw new IllegalStateException("Could not cancel the subscription", ex);
        }
    }

    // -----------------------------------------------------------------------
    // Webhooks
    // -----------------------------------------------------------------------

    /**
     * Verifies the signature and translates the event.
     *
     * <h2>Why the signature is checked by hand, before anything is parsed</h2>
     *
     * <p>The obvious way to write this is one call to
     * {@link Webhook#constructEvent}, which both verifies and parses. This
     * code used to do exactly that, and it was wrong, because of the order
     * those two steps happen in inside the SDK:
     *
     * <pre>
     *   constructEvent(body, header, secret):
     *       1. parse the body into an Event      &lt;-- runs first
     *       2. verify the signature              &lt;-- runs second
     * </pre>
     *
     * <p>So a body that is not valid Stripe JSON blows up in step 1 with a
     * Gson {@code JsonSyntaxException} - which is not a
     * {@link SignatureVerificationException}, so the catch below never saw it,
     * so it travelled up as an unexpected error and the controller answered
     * <b>200 OK</b> to a request whose signature had never been looked at.
     *
     * <p>Nothing was granted, because the parse failed before any subscription
     * could be touched. But the endpoint told an unauthenticated caller
     * "received", and logged a genuine-payment-lost alert for traffic that was
     * just noise. Worse, it meant the code's central promise - "past this
     * line, Stripe really sent it" - held only by accident of SDK internals.
     *
     * <p>Hence the two explicit steps below. Verify first, using
     * {@link Webhook.Signature#verifyHeader}, which only ever does signature
     * work. Parse second. That way there is exactly one way past this method
     * with an unverified body: there isn't one.
     *
     * <p>Verification itself is three things that all matter: HMAC-SHA256 over
     * the exact raw bytes, a constant-time comparison, and a timestamp
     * tolerance so a captured request cannot be replayed tomorrow. That is why
     * the Stripe SDK is a dependency rather than hand-rolled HTTP.
     */
    @Override
    public PaymentWebhookEvent verifyAndTranslate(String rawBody, String signatureHeader) {

        // ---- Step 1: is this really from Stripe? Nothing else happens first.
        if (signatureHeader == null || signatureHeader.isBlank()) {
            // Treated exactly like a bad signature rather than a validation
            // error, because to an attacker they should be indistinguishable.
            log.warn("Rejected a billing webhook that carried no signature header.");
            throw new WebhookSignatureException("Missing webhook signature");
        }
        try {
            Webhook.Signature.verifyHeader(
                    rawBody, signatureHeader, webhookSecret, SIGNATURE_TOLERANCE_SECONDS);
        } catch (SignatureVerificationException ex) {
            // WARN with no body logged. A failing signature is either an
            // attacker or a wrong webhook secret, and both are worth seeing.
            log.warn("Rejected a billing webhook with an invalid signature.");
            throw new WebhookSignatureException("Invalid webhook signature", ex);
        }

        // ---- Step 2: only now is it safe to read the body.
        //
        // A failure here means Stripe sent us something we cannot understand,
        // which is our problem and not a rejection: it is signed, so it is
        // genuine. The controller records it and answers 200, because making
        // Stripe retry a body that will fail to parse identically every time
        // achieves nothing.
        Event event;
        try {
            event = Webhook.constructEvent(
                    rawBody, signatureHeader, webhookSecret, SIGNATURE_TOLERANCE_SECONDS);
        } catch (Exception ex) {
            log.error("A correctly signed Stripe webhook could not be parsed.", ex);
            throw new WebhookUnreadableException("Signed webhook could not be parsed", ex);
        }

        return switch (event.getType()) {

            // A subscription was created, renewed, or changed.
            case "customer.subscription.created",
                 "customer.subscription.updated" -> fromSubscription(event, rawBody);

            case "customer.subscription.deleted" ->
                    fromSubscription(event, rawBody, PaymentWebhookEvent.SUBSCRIPTION_CANCELED);

            case "invoice.paid" -> fromInvoice(event, rawBody);

            // Everything else is stored and ignored. Stripe sends dozens of
            // event types; acknowledging them with a 200 and doing nothing is
            // correct, and much better than returning an error and having
            // Stripe retry an event we were never going to use.
            default -> new PaymentWebhookEvent(
                    event.getId(), PaymentWebhookEvent.IGNORED, rawBody,
                    null, null, null, null, null, null, false, null, null, null);
        };
    }

    /** Translates a subscription event, deriving the status from Stripe's. */
    private PaymentWebhookEvent fromSubscription(Event event, String rawBody) {

        Subscription subscription = extract(event, Subscription.class);
        if (subscription == null) {
            return ignored(event, rawBody);
        }

        // Stripe's status vocabulary mapped onto ours, in one visible place.
        //
        // Note that past_due maps to its own type rather than to cancelled. A
        // failed card must not lock somebody out of their mood history and
        // their upcoming appointment on the same day - Stripe retries for a
        // fortnight, and most failures are an expired card.
        String type = switch (subscription.getStatus()) {
            case "active", "trialing" -> PaymentWebhookEvent.SUBSCRIPTION_ACTIVE;
            case "past_due", "unpaid" -> PaymentWebhookEvent.SUBSCRIPTION_PAST_DUE;
            case "canceled", "incomplete_expired" -> PaymentWebhookEvent.SUBSCRIPTION_CANCELED;
            default -> PaymentWebhookEvent.IGNORED;
        };

        return fromSubscription(event, rawBody, type);
    }

    private PaymentWebhookEvent fromSubscription(Event event, String rawBody, String type) {

        Subscription subscription = extract(event, Subscription.class);
        if (subscription == null) {
            return ignored(event, rawBody);
        }

        Map<String, String> metadata = Optional.ofNullable(subscription.getMetadata())
                .orElse(Map.of());

        return new PaymentWebhookEvent(
                event.getId(),
                type,
                rawBody,
                metadata.get(METADATA_USER_ID),
                subscription.getId(),
                subscription.getCustomer(),
                metadata.get(METADATA_PLAN_CODE),
                epochToInstant(subscription.getCurrentPeriodStart()),
                epochToInstant(subscription.getCurrentPeriodEnd()),
                Boolean.TRUE.equals(subscription.getCancelAtPeriodEnd()),
                null, null, null);
    }

    private PaymentWebhookEvent fromInvoice(Event event, String rawBody) {

        Invoice invoice = extract(event, Invoice.class);
        if (invoice == null) {
            return ignored(event, rawBody);
        }

        return new PaymentWebhookEvent(
                event.getId(),
                PaymentWebhookEvent.INVOICE_PAID,
                rawBody,
                null,
                null,
                invoice.getCustomer(),
                null,
                null,
                null,
                false,
                invoice.getId(),
                invoice.getAmountPaid() == null ? 0 : invoice.getAmountPaid().intValue(),
                invoice.getCurrency() == null ? "usd" : invoice.getCurrency().toUpperCase(java.util.Locale.ROOT));
    }

    /**
     * Pulls the typed object out of the event.
     *
     * <p>Returns null rather than throwing when the SDK cannot deserialise it,
     * which happens when Stripe's API version differs from the SDK's. An
     * unreadable event becomes an IGNORED one that is still stored, instead of
     * a 500 that Stripe retries for days.
     */
    private <T> T extract(Event event, Class<T> type) {
        try {
            Object object = event.getDataObjectDeserializer().getObject().orElse(null);
            return type.isInstance(object) ? type.cast(object) : null;
        } catch (Exception ex) {
            log.warn("Could not deserialise Stripe event {} of type {}",
                    event.getId(), event.getType());
            return null;
        }
    }

    private PaymentWebhookEvent ignored(Event event, String rawBody) {
        return new PaymentWebhookEvent(event.getId(), PaymentWebhookEvent.IGNORED, rawBody,
                null, null, null, null, null, null, false, null, null, null);
    }

    private Instant epochToInstant(Long epochSeconds) {
        return epochSeconds == null ? null : Instant.ofEpochSecond(epochSeconds);
    }

    @Override
    public String providerName() {
        return "Stripe";
    }

    @Override
    public boolean isLive() {
        return true;
    }
}
