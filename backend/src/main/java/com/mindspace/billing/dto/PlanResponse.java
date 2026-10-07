package com.mindspace.billing.dto;

import java.util.List;
import java.util.UUID;

/**
 * One plan, as the pricing page shows it.
 *
 * <p>{@code features} is a list of plain sentences built from the plan's limits
 * rather than the raw JSON. The pricing page should not have to know that
 * {@code -1} means unlimited, and having two places translate that convention
 * is how the website ends up disagreeing with the code.
 *
 * @param id           the plan id, needed to start checkout
 * @param code         FREE, PREMIUM or PSYCHIATRIST_LISTED
 * @param name         its display name
 * @param description  one line
 * @param priceCents   the price in the smallest currency unit
 * @param currency     ISO currency code
 * @param interval     MONTH, YEAR or NONE
 * @param features     human-readable bullet points
 * @param current      whether this is the caller's current plan
 */
public record PlanResponse(
        UUID id,
        String code,
        String name,
        String description,
        int priceCents,
        String currency,
        String interval,
        List<String> features,
        boolean current
) {
}
