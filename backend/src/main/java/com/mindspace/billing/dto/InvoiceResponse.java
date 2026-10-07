package com.mindspace.billing.dto;

import java.time.Instant;

/**
 * One line on the billing history page.
 *
 * @param amountCents what was charged, in the smallest currency unit
 * @param currency    ISO currency code
 * @param status      DRAFT, OPEN, PAID, VOID or UNCOLLECTIBLE
 * @param paidAt      when it was paid, null if it was not
 * @param createdAt   when it was issued
 */
public record InvoiceResponse(
        int amountCents,
        String currency,
        String status,
        Instant paidAt,
        Instant createdAt
) {
}
