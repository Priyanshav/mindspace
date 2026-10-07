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
import java.util.UUID;

/**
 * A copy of one invoice from the payment provider.
 *
 * <p>Copied rather than fetched on demand so the billing history page works
 * when the provider's API is slow, and so a user can still see what they were
 * charged after their subscription ends.
 *
 * <p>Note what is not here: no card number, no last four digits, no name on
 * card, no billing address. None of it is needed to show somebody their
 * payment history, and storing card data brings PCI obligations that this
 * platform has no reason to take on. The provider holds all of it.
 */
@Entity
@Table(name = "invoices")
@Getter
@Setter
@NoArgsConstructor
public class Invoice {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false, length = 120)
    private String providerInvoiceId;

    /**
     * The amount in the smallest currency unit.
     *
     * <p>Integer cents, never a floating point amount. 0.1 + 0.2 is not 0.3 in
     * binary floating point, and money that does not add up is the one bug a
     * user will always notice.
     */
    @Column(nullable = false)
    private int amountCents;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    /** DRAFT, OPEN, PAID, VOID or UNCOLLECTIBLE. */
    @Column(nullable = false, length = 15)
    private String status;

    private Instant paidAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
