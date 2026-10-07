package com.mindspace.billing.dto;

import java.time.Instant;

/**
 * The caller's subscription.
 *
 * @param planCode          which plan they are on; FREE when they have no
 *                          subscription at all
 * @param planName          its display name
 * @param status            ACTIVE, TRIALING, PAST_DUE, CANCELED or NONE
 * @param currentPeriodEnd  when the paid period ends, null on the free plan
 * @param cancelAtPeriodEnd whether it stops at the end of the period
 * @param paymentsAreLive   false when the platform is in mock payment mode, so
 *                          a test subscription is never mistaken for a real one
 * @param statusMessage     what to tell the user about their billing state
 */
public record SubscriptionResponse(
        String planCode,
        String planName,
        String status,
        Instant currentPeriodEnd,
        boolean cancelAtPeriodEnd,
        boolean paymentsAreLive,
        String statusMessage
) {
}
