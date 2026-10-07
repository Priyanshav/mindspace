package com.mindspace.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * A user's subscription.
 *
 * <p>A partial unique index in the schema allows only one row per user with a
 * live status, so a user cannot end up subscribed twice - which otherwise
 * happens when a payment webhook is delivered twice, and it is the sort of bug
 * that generates refund requests.
 *
 * <p>{@code cancelAtPeriodEnd} rather than deleting on cancellation. Somebody
 * who cancels has paid until the end of the month and keeps their access until
 * then. Cutting them off at the moment they cancel would be taking money for
 * nothing.
 */
@Entity
@Table(name = "subscriptions")
@Getter
@Setter
@NoArgsConstructor
public class Subscription {

    /** The statuses that still grant paid access. */
    public static final Set<String> LIVE_STATUSES = Set.of("TRIALING", "ACTIVE", "PAST_DUE");

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private UUID planId;

    @Column(nullable = false, length = 20)
    private String provider = "STRIPE";

    @Column(length = 120)
    private String providerSubscriptionId;

    @Column(length = 120)
    private String providerCustomerId;

    /** TRIALING, ACTIVE, PAST_DUE, CANCELED or INCOMPLETE. */
    @Column(nullable = false, length = 15)
    private String status = "ACTIVE";

    private Instant currentPeriodStart;

    private Instant currentPeriodEnd;

    @Column(nullable = false)
    private boolean cancelAtPeriodEnd = false;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * Whether this subscription currently grants access.
     *
     * <p>PAST_DUE counts as live. A failed card should not lock somebody out of
     * their mood history and their upcoming appointment the same day - Stripe
     * retries for a fortnight, and cutting access on the first failure would
     * hurt people over what is usually an expired card.
     */
    public boolean grantsAccess() {
        return LIVE_STATUSES.contains(status);
    }
}
