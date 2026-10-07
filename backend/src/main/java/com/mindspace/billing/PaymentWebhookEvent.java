package com.mindspace.billing;

import java.time.Instant;

/**
 * A webhook from the payment provider, translated into our own vocabulary.
 *
 * <p>The point of this record is that {@link BillingService} never touches a
 * Stripe class. Everything provider-specific stops at
 * {@link StripePaymentProvider}, so swapping provider means writing one new
 * implementation rather than changing the subscription logic - and so the
 * subscription logic can be read without knowing Stripe's object model.
 *
 * @param providerEventId    the provider's id for this delivery, used to
 *                           detect a retry of something already handled
 * @param eventType          our own type: SUBSCRIPTION_ACTIVE,
 *                           SUBSCRIPTION_PAST_DUE, SUBSCRIPTION_CANCELED,
 *                           INVOICE_PAID or IGNORED
 * @param rawPayload         the provider's JSON, stored for later diagnosis
 * @param userId             our user id, carried through checkout metadata
 * @param subscriptionId     the provider's subscription id
 * @param customerId         the provider's customer id
 * @param planCode           which plan, from the checkout metadata
 * @param periodStart        start of the paid period
 * @param periodEnd          end of the paid period
 * @param cancelAtPeriodEnd  whether it is set to stop at the end of the period
 * @param invoiceId          the provider's invoice id, for INVOICE_PAID
 * @param amountCents        the invoice amount
 * @param currency           the invoice currency
 */
public record PaymentWebhookEvent(
        String providerEventId,
        String eventType,
        String rawPayload,
        String userId,
        String subscriptionId,
        String customerId,
        String planCode,
        Instant periodStart,
        Instant periodEnd,
        boolean cancelAtPeriodEnd,
        String invoiceId,
        Integer amountCents,
        String currency
) {
    /** Events we recognise but do nothing about. */
    public static final String IGNORED = "IGNORED";

    public static final String SUBSCRIPTION_ACTIVE = "SUBSCRIPTION_ACTIVE";
    public static final String SUBSCRIPTION_PAST_DUE = "SUBSCRIPTION_PAST_DUE";
    public static final String SUBSCRIPTION_CANCELED = "SUBSCRIPTION_CANCELED";
    public static final String INVOICE_PAID = "INVOICE_PAID";
}
