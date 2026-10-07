package com.mindspace.billing.dto;

/**
 * Where to send the browser to pay.
 *
 * @param checkoutUrl the payment provider's hosted checkout page, or NULL when
 *                    billing is running in mock mode (no Stripe key
 *                    configured). In mock mode the subscription is activated
 *                    immediately and there is nowhere to send the user, so the
 *                    client must check this for null before navigating.
 *                    <p>The null case is the reason this is documented so
 *                    loudly: the generated TypeScript type follows this
 *                    javadoc, and an earlier version of this endpoint returned
 *                    an untyped map, which produced a client type promising a
 *                    string that is always present. The code guarded against
 *                    null anyway - correctly - but the type said the guard was
 *                    dead code, which is how a guard gets deleted later.
 */
public record CheckoutSessionResponse(String checkoutUrl) {
}
