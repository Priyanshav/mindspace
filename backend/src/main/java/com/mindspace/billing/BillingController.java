package com.mindspace.billing;

import com.mindspace.billing.dto.InvoiceResponse;
import com.mindspace.billing.dto.CheckoutSessionResponse;
import com.mindspace.billing.dto.PlanResponse;
import com.mindspace.billing.dto.StartCheckoutRequest;
import com.mindspace.billing.dto.SubscriptionResponse;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Plans, checkout, and the payment provider's webhook.
 *
 * <p>Two things here are worth reading carefully: why the webhook takes a
 * {@code String} body, and why it is public.
 */
@RestController
@Tag(name = "Billing and subscriptions")
public class BillingController {

    private static final Logger log = LoggerFactory.getLogger(BillingController.class);

    private final BillingService billingService;

    public BillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    // -----------------------------------------------------------------------
    // Plans
    // -----------------------------------------------------------------------

    /**
     * The pricing page's data.
     *
     * <p>Public, so the marketing site can show prices without a sign-up wall.
     * {@code caller} is null for a guest, and then no plan is marked as the
     * current one.
     */
    @GetMapping("/api/plans")
    @Operation(summary = "The plans on sale",
            description = "Public. The feature bullet points are generated from the same "
                    + "limits the code enforces, so the pricing page cannot promise "
                    + "something the platform does not allow.")
    public ResponseEntity<List<PlanResponse>> plans(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(
                billingService.availablePlans(caller == null ? null : caller.id()));
    }

    // -----------------------------------------------------------------------
    // The caller's own billing
    // -----------------------------------------------------------------------

    @GetMapping("/api/billing/subscription")
    @PreAuthorize("hasAuthority('" + Permissions.BILLING_SELF_MANAGE + "')")
    @Operation(summary = "The caller's subscription",
            description = "Always answers, returning the FREE plan when there is no "
                    + "subscription rather than a 404 - having no subscription is a "
                    + "normal state, not an error.")
    public ResponseEntity<SubscriptionResponse> subscription(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(billingService.mySubscription(caller.id()));
    }

    @GetMapping("/api/billing/invoices")
    @PreAuthorize("hasAuthority('" + Permissions.BILLING_SELF_MANAGE + "')")
    @Operation(summary = "The caller's payment history")
    public ResponseEntity<List<InvoiceResponse>> invoices(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(billingService.myInvoices(caller.id()));
    }

    /**
     * Starts checkout.
     *
     * <p>Returns a URL for the client to navigate to, rather than a 302. A
     * redirect from an XHR call is followed by the browser transparently and
     * lands the JSON client on a payment page it cannot render. Handing back
     * the URL leaves the navigation to the code that knows it is a navigation.
     */
    @PostMapping("/api/billing/checkout")
    @PreAuthorize("hasAuthority('" + Permissions.BILLING_SELF_MANAGE + "')")
    @Operation(summary = "Begin an upgrade",
            description = "Returns a checkout URL to navigate to. Grants nothing on its "
                    + "own - access is granted by the provider's signed webhook. Returns "
                    + "409 ALREADY_SUBSCRIBED or PLAN_NOT_PURCHASABLE.")
    public ResponseEntity<CheckoutSessionResponse> checkout(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @Valid @RequestBody StartCheckoutRequest request) {

        String url = billingService.startCheckout(caller.id(), request);
        return ResponseEntity.ok(new CheckoutSessionResponse(url));
    }

    @PostMapping("/api/billing/cancel")
    @PreAuthorize("hasAuthority('" + Permissions.BILLING_SELF_MANAGE + "')")
    @Operation(summary = "Cancel at the end of the paid period",
            description = "Access continues until the period ends, because it has been "
                    + "paid for.")
    public ResponseEntity<SubscriptionResponse> cancel(
            @AuthenticationPrincipal AuthenticatedUser caller) {

        return ResponseEntity.ok(billingService.cancelAtPeriodEnd(caller.id()));
    }

    // -----------------------------------------------------------------------
    // The webhook
    // -----------------------------------------------------------------------

    /**
     * The payment provider telling us what happened.
     *
     * <h2>Why the body is a String</h2>
     *
     * <p>Because the signature is computed over the <b>exact bytes</b> the
     * provider sent. If this took a mapped object, Spring would parse the JSON
     * and the raw body would be gone - and re-serialising it produces different
     * bytes, since key order and whitespace change. The signature would then
     * never verify, and the natural "fix" for that is to stop checking the
     * signature. That is how a public endpoint ends up accepting forged
     * payment confirmations.
     *
     * <p>So: raw String in, verify, then parse.
     *
     * <h2>Why it is public</h2>
     *
     * <p>It has no {@code @PreAuthorize} and is listed as {@code permitAll} in
     * {@link com.mindspace.security.SecurityConfig}, because the caller is
     * Stripe and not a signed-in user. It is not unprotected: the signature is
     * the credential, verified with HMAC and a timestamp tolerance inside
     * {@link StripePaymentProvider#verifyAndTranslate}.
     *
     * <h2>What each answer means</h2>
     *
     * <p>A non-2xx makes the provider retry, for days. That is right for a
     * delivery we failed to process and wrong for one we processed
     * successfully, one we had already seen, or one we do not care about. Since
     * failures are recorded in {@code billing_events} with the error and can be
     * replayed, 200 with a stored error is more useful than a retry storm.
     *
     * <p>So there are exactly three outcomes, one exception type each:
     *
     * <ul>
     *   <li>{@link WebhookSignatureException} - missing or forged signature.
     *       <b>400</b>, and Stripe should not retry, because this is not a
     *       delivery problem.</li>
     *   <li>{@link WebhookNotVerifiableException} - no webhook secret is
     *       configured, so the signature cannot be checked at all.
     *       <b>503</b>, so the provider keeps retrying while somebody fixes
     *       the configuration.</li>
     *   <li>anything else - <b>200</b>, with the failure stored for replay.</li>
     * </ul>
     *
     * <p>Those are three named types rather than {@code IllegalArgumentException}
     * and {@code IllegalStateException} on purpose. The earlier version keyed
     * the 503 off {@code IllegalStateException}, which this package throws from
     * six unrelated places, so an unrelated failure could have been reported to
     * Stripe as "payments not configured".
     *
     * <p>The invariant worth protecting: reaching the catch-all below means the
     * signature already verified. See
     * {@link StripePaymentProvider#verifyAndTranslate} for why that ordering
     * needed to be written out by hand.
     */
    @PostMapping("/api/billing/webhook")
    @Operation(summary = "Payment provider webhook",
            description = "Public by necessity; authenticated by the provider's signature "
                    + "over the raw body. Answers 200 for anything it has stored, and 400 "
                    + "only for an invalid signature.")
    public ResponseEntity<Map<String, String>> webhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "Stripe-Signature", required = false) String signature) {

        try {
            billingService.handleWebhook(rawBody, signature);
            return ResponseEntity.ok(Map.of("received", "true"));

        } catch (WebhookSignatureException ex) {
            // Not from Stripe, or not from this Stripe account. The response
            // body says nothing useful on purpose - it is the only reply an
            // unauthenticated caller can get out of this endpoint.
            return ResponseEntity.badRequest().body(Map.of("error", "invalid signature"));

        } catch (WebhookNotVerifiableException ex) {
            log.error("Billing webhook arrived but the provider cannot verify it: {}",
                    ex.getMessage());
            return ResponseEntity.status(503).body(Map.of("error", "billing not configured"));

        } catch (Exception ex) {
            // Anything else: 200 so the provider stops retrying, with the
            // failure already recorded for replay. Logged at ERROR because
            // somebody has probably paid and not received what they paid for.
            log.error("Billing webhook failed", ex);
            return ResponseEntity.ok(Map.of("received", "true", "stored", "with error"));
        }
    }
}
