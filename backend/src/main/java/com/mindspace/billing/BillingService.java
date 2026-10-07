package com.mindspace.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mindspace.billing.dto.InvoiceResponse;
import com.mindspace.billing.dto.PlanResponse;
import com.mindspace.billing.dto.StartCheckoutRequest;
import com.mindspace.billing.dto.SubscriptionResponse;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.notifications.NotificationService;
import com.mindspace.notifications.NotificationTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Subscriptions, checkout, and the webhook that decides what really happened.
 *
 * <h2>The one rule to remember</h2>
 *
 * <p><b>The webhook is the source of truth. The browser is not.</b>
 *
 * <p>{@link #startCheckout} hands back a URL and changes nothing. Access is
 * granted only by {@link #handleWebhook}, from an event whose signature the
 * provider signed. If the success redirect granted access, typing that URL
 * would be a free Premium subscription - and the happy path would look
 * identical, so nobody would notice.
 *
 * <p>The one exception is mock mode, where the subscription is activated
 * immediately because there is no provider to hear from. That path cannot reach
 * production: {@link BillingConfiguration} refuses to start without real keys.
 *
 * <h2>Why a failed payment does not cut anybody off</h2>
 *
 * <p>PAST_DUE still grants access - see {@link Subscription#grantsAccess}.
 * Stripe retries a failed card for about two weeks and most failures are an
 * expired card. Locking somebody out of their mood history and their upcoming
 * appointment the same afternoon, over a card that needs renewing, would be
 * both unkind and bad business.
 */
@Service
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final PlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final BillingEventRepository billingEventRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentProvider paymentProvider;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final String frontendBaseUrl;

    public BillingService(PlanRepository planRepository,
                          SubscriptionRepository subscriptionRepository,
                          BillingEventRepository billingEventRepository,
                          InvoiceRepository invoiceRepository,
                          PaymentProvider paymentProvider,
                          NotificationService notificationService,
                          ObjectMapper objectMapper,
                          @Value("${mindspace.frontend-base-url:http://localhost:5173}")
                          String frontendBaseUrl) {
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.billingEventRepository = billingEventRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentProvider = paymentProvider;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    // -----------------------------------------------------------------------
    // The pricing page
    // -----------------------------------------------------------------------

    /**
     * Every plan on sale.
     *
     * @param callerUserId null for a guest looking at the pricing page
     */
    @Transactional(readOnly = true)
    public List<PlanResponse> availablePlans(UUID callerUserId) {

        String currentCode = callerUserId == null ? null : currentPlanCode(callerUserId);

        List<PlanResponse> responses = new ArrayList<>();
        for (Plan plan : planRepository.findByIsActiveTrueOrderByPriceCentsAsc()) {

            // The practitioner listing plan is not something a patient buys -
            // it is what a verified practitioner is on. Hiding it from the
            // pricing page avoids the obvious confusion of somebody
            // "upgrading" to a psychiatrist listing.
            if ("PSYCHIATRIST_LISTED".equals(plan.getCode())) {
                continue;
            }

            responses.add(new PlanResponse(
                    plan.getId(),
                    plan.getCode(),
                    plan.getName(),
                    plan.getDescription(),
                    plan.getPriceCents(),
                    plan.getCurrency(),
                    plan.getBillingInterval(),
                    describeFeatures(plan),
                    plan.getCode().equals(currentCode)));
        }
        return responses;
    }

    /**
     * Turns a plan's limits into sentences.
     *
     * <p>Built from the same JSON the enforcement reads, so the pricing page
     * cannot promise something the code does not allow. Writing the bullet
     * points by hand in the frontend is how a marketing page ends up claiming
     * unlimited history on a plan that has fourteen days.
     */
    private List<String> describeFeatures(Plan plan) {

        PlanFeatures features = PlanFeatures.of(plan, objectMapper);
        List<String> bullets = new ArrayList<>();

        Integer chatLimit = features.limit(PlanFeatures.CHATBOT_DAILY_MESSAGES, 0);
        bullets.add(chatLimit == null
                ? "Unlimited support assistant messages"
                : chatLimit + " support assistant messages a day");

        Integer historyDays = features.limit(PlanFeatures.MOOD_HISTORY_DAYS, 0);
        bullets.add(historyDays == null
                ? "Your complete mood history, for as long as you want it"
                : "The last " + historyDays + " days of mood history");

        // Said explicitly on every plan, because it is the thing people most
        // reasonably worry about on a paid mental health product.
        bullets.add("Unlimited daily check-ins, on every plan");

        Integer uploads = features.limit(PlanFeatures.CONTENT_UPLOADS, 0);
        if (uploads == null) {
            bullets.add("Unlimited uploads to the library");
        } else if (uploads > 0) {
            bullets.add("Up to " + uploads + " uploads to the library");
        }

        if (features.enabled(PlanFeatures.PRIORITY_BOOKING)) {
            bullets.add("Priority booking with practitioners");
        }
        if (features.enabled(PlanFeatures.EXPORT_DATA)) {
            bullets.add("Export everything you've written, any time");
        }

        return bullets;
    }

    // -----------------------------------------------------------------------
    // The caller's own subscription
    // -----------------------------------------------------------------------

    @Transactional(readOnly = true)
    public SubscriptionResponse mySubscription(UUID userId) {

        Optional<Subscription> live = subscriptionRepository.findLiveForUser(userId);

        if (live.isEmpty()) {
            Plan free = planRepository.findByCode("FREE").orElse(null);
            return new SubscriptionResponse(
                    "FREE",
                    free == null ? "Free" : free.getName(),
                    "NONE",
                    null,
                    false,
                    paymentProvider.isLive(),
                    "You're on the free plan.");
        }

        Subscription subscription = live.get();
        Plan plan = planRepository.findById(subscription.getPlanId()).orElse(null);

        return new SubscriptionResponse(
                plan == null ? "UNKNOWN" : plan.getCode(),
                plan == null ? "Unknown plan" : plan.getName(),
                subscription.getStatus(),
                subscription.getCurrentPeriodEnd(),
                subscription.isCancelAtPeriodEnd(),
                paymentProvider.isLive(),
                statusMessageFor(subscription));
    }

    /**
     * What to tell the user about their billing state.
     *
     * <p>The PAST_DUE message is the one that matters. It has to explain what
     * happened, say clearly that nothing has been taken away, and give one
     * action - in that order. A red "payment failed" banner with no
     * reassurance, on a mental health app, is a bad thing to show somebody.
     */
    private String statusMessageFor(Subscription subscription) {

        if ("PAST_DUE".equals(subscription.getStatus())) {
            return "We couldn't take your last payment - usually that's just an expired "
                    + "card. Nothing has changed about your account and you still have "
                    + "everything you had. You can update your card whenever suits you.";
        }
        if (subscription.isCancelAtPeriodEnd()) {
            return "Your subscription is set to end, and you keep everything until then. "
                    + "You can turn it back on any time before that.";
        }
        if ("TRIALING".equals(subscription.getStatus())) {
            return "You're on a free trial.";
        }
        return "Your subscription is active. Thank you for supporting MindSpace.";
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> myInvoices(UUID userId) {

        List<InvoiceResponse> responses = new ArrayList<>();
        for (Invoice invoice : invoiceRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            responses.add(new InvoiceResponse(
                    invoice.getAmountCents(),
                    invoice.getCurrency(),
                    invoice.getStatus(),
                    invoice.getPaidAt(),
                    invoice.getCreatedAt()));
        }
        return responses;
    }

    // -----------------------------------------------------------------------
    // Starting a subscription
    // -----------------------------------------------------------------------

    /**
     * Begins checkout and returns where to send the browser.
     *
     * <p>Changes nothing about the user's access. See the class comment.
     *
     * @return the URL to redirect to
     */
    @Transactional
    public String startCheckout(UUID userId, StartCheckoutRequest request) {

        String planCode = request.planCode().trim().toUpperCase(Locale.ROOT);

        Plan plan = planRepository.findByCode(planCode)
                .orElseThrow(() -> new NotFoundException("We couldn't find that plan."));

        if (plan.getPriceCents() == 0) {
            throw new ConflictException("PLAN_NOT_PURCHASABLE",
                    "The " + plan.getName() + " plan is free - there's nothing to pay.");
        }

        requireNotAlreadyPaying(userId);

        String successUrl = frontendBaseUrl + "/settings/billing?checkout=success";
        String cancelUrl = frontendBaseUrl + "/settings/billing?checkout=cancelled";

        String checkoutUrl = paymentProvider.createCheckoutUrl(userId, plan, successUrl, cancelUrl);

        // Mock mode only: there is no provider to send a webhook, so the
        // subscription is activated here. Impossible in production - see
        // BillingConfiguration.
        if (!paymentProvider.isLive()) {
            activateSubscription(userId, plan, "MOCK-" + UUID.randomUUID(), null,
                    Instant.now(), MockPaymentProvider.mockPeriodEnd(), false);
            log.warn("MOCK PAYMENTS: activated {} for user {} without taking money.",
                    plan.getCode(), userId);
        }

        return checkoutUrl;
    }

    /**
     * Refuses a second subscription, but only if the first one is a paid one.
     *
     * <h2>The bug this method exists to fix</h2>
     *
     * <p>This check used to be "does the user have any live subscription?",
     * which reads correctly and was wrong. A user on the Free plan can have a
     * live subscription row - the demo seed creates one, and so does anything
     * that records "this person is on Free" explicitly. For every one of those
     * users, the upgrade button returned ALREADY_SUBSCRIBED and there was no
     * way to pay us any money.
     *
     * <p>It is worth noticing how this failed. Nothing errored, nothing was
     * logged, and the message the user saw was a plausible sentence. The only
     * symptom was that a subset of users could not subscribe, and which subset
     * depended on whether a Free row happened to exist for them.
     *
     * <p>The real rule is narrower than "already subscribed": refuse only when
     * the existing subscription is for a plan that costs money, because that is
     * the case where a second one means charging somebody twice.
     */
    private void requireNotAlreadyPaying(UUID userId) {

        Optional<Subscription> live = subscriptionRepository.findLiveForUser(userId);
        if (live.isEmpty()) {
            return;
        }

        Plan existingPlan = planRepository.findById(live.get().getPlanId()).orElse(null);

        // No plan row, or a free one: upgrading is fine, and activateSubscription
        // updates the existing row rather than inserting a second one, so the
        // partial unique index in V18 is respected.
        if (existingPlan == null || existingPlan.getPriceCents() == 0) {
            return;
        }

        throw new ConflictException("ALREADY_SUBSCRIBED",
                "You already have an active subscription. You can change or cancel it "
                        + "from this page.");
    }

    /** Sets the subscription to stop at the end of the paid period. */
    @Transactional
    public SubscriptionResponse cancelAtPeriodEnd(UUID userId) {

        Subscription subscription = subscriptionRepository.findLiveForUser(userId)
                .orElseThrow(() -> new ConflictException("NOT_SUBSCRIBED",
                        "You don't have a subscription to cancel."));

        // The same trap as the upgrade path: a Free plan row is a live
        // subscription, and "cancel" on the free plan is meaningless.
        Plan plan = planRepository.findById(subscription.getPlanId()).orElse(null);
        if (plan != null && plan.getPriceCents() == 0) {
            throw new ConflictException("NOT_SUBSCRIBED",
                    "You're on the free plan - there's nothing to cancel.");
        }

        if (subscription.getProviderSubscriptionId() != null && paymentProvider.isLive()) {
            paymentProvider.cancelAtPeriodEnd(subscription.getProviderSubscriptionId());
        }

        subscription.setCancelAtPeriodEnd(true);
        subscription.setUpdatedAt(Instant.now());
        subscriptionRepository.save(subscription);

        return mySubscription(userId);
    }

    // -----------------------------------------------------------------------
    // The webhook
    // -----------------------------------------------------------------------

    /**
     * Handles one webhook delivery.
     *
     * <p>The order here is the whole safety of the flow:
     *
     * <ol>
     *   <li><b>Verify the signature.</b> Throws if it does not match, before
     *       anything is read from the body.</li>
     *   <li><b>Record the delivery.</b> Unique on the provider's event id, so a
     *       retry of something already handled is skipped rather than applied
     *       twice.</li>
     *   <li><b>Then act.</b></li>
     * </ol>
     *
     * @param rawBody         the body exactly as received
     * @param signatureHeader the provider's signature header
     */
    @Transactional
    public void handleWebhook(String rawBody, String signatureHeader) {

        PaymentWebhookEvent event = paymentProvider.verifyAndTranslate(rawBody, signatureHeader);

        // A delivery we have already processed. Stripe retries, so this is
        // normal rather than an error, and the answer is to do nothing and
        // return 200 so it stops retrying.
        if (billingEventRepository
                .findByProviderAndProviderEventId("STRIPE", event.providerEventId())
                .isPresent()) {
            log.info("Skipping billing event {} - already handled.", event.providerEventId());
            return;
        }

        BillingEvent record = new BillingEvent();
        record.setProviderEventId(event.providerEventId());
        record.setEventType(event.eventType());
        record.setPayload(event.rawPayload());
        BillingEvent saved = billingEventRepository.save(record);

        try {
            apply(event);
            saved.setProcessedAt(Instant.now());
        } catch (Exception ex) {
            // The error is recorded on the row and the delivery is NOT rolled
            // back, so there is something to look at and replay. Rethrowing
            // would lose the record of what arrived.
            log.error("Could not apply billing event {}", event.providerEventId(), ex);
            saved.setProcessingError(ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }

        billingEventRepository.save(saved);
    }

    /** Applies one translated event. */
    private void apply(PaymentWebhookEvent event) {

        switch (event.eventType()) {

            case PaymentWebhookEvent.SUBSCRIPTION_ACTIVE -> {
                UUID userId = requireUserId(event);
                Plan plan = requirePlan(event);
                activateSubscription(userId, plan, event.subscriptionId(), event.customerId(),
                        event.periodStart(), event.periodEnd(), event.cancelAtPeriodEnd());

                notificationService.notifyUser(userId,
                        NotificationTypes.SUBSCRIPTION_STARTED,
                        "You're on " + plan.getName(),
                        "Thank you for supporting MindSpace.",
                        "/settings/billing");
            }

            case PaymentWebhookEvent.SUBSCRIPTION_PAST_DUE -> {
                UUID userId = requireUserId(event);
                updateStatus(event.subscriptionId(), "PAST_DUE");

                notificationService.notifyUser(userId,
                        NotificationTypes.SUBSCRIPTION_PAYMENT_FAILED,
                        "We couldn't take your payment",
                        "Usually that's just an expired card. Nothing has changed about "
                                + "your account - you can update your card when it suits you.",
                        "/settings/billing");
            }

            case PaymentWebhookEvent.SUBSCRIPTION_CANCELED -> {
                UUID userId = requireUserId(event);
                updateStatus(event.subscriptionId(), "CANCELED");

                notificationService.notifyUser(userId,
                        NotificationTypes.SUBSCRIPTION_ENDED,
                        "Your subscription has ended",
                        "You're back on the free plan. Everything you've written is still "
                                + "here - nothing has been deleted.",
                        "/settings/billing");
            }

            case PaymentWebhookEvent.INVOICE_PAID -> recordInvoice(event);

            // IGNORED and anything unrecognised: the delivery is stored and
            // acknowledged. Returning an error would make the provider retry
            // an event we were never going to use.
            default -> log.debug("Ignoring billing event type {}", event.eventType());
        }
    }

    /**
     * Creates or updates the user's subscription row.
     *
     * <p>Updates in place when a row for this provider subscription already
     * exists. That is what makes a renewal a new period on the same
     * subscription rather than a second subscription, and it is why the
     * provider's subscription id is stored at all.
     */
    private void activateSubscription(UUID userId, Plan plan, String providerSubscriptionId,
                                      String providerCustomerId, Instant periodStart,
                                      Instant periodEnd, boolean cancelAtPeriodEnd) {

        Subscription subscription = subscriptionRepository
                .findByProviderSubscriptionId(providerSubscriptionId)
                .or(() -> subscriptionRepository.findLiveForUser(userId))
                .orElseGet(Subscription::new);

        if (subscription.getId() == null) {
            subscription.setUserId(userId);
        }

        subscription.setPlanId(plan.getId());
        subscription.setProvider(paymentProvider.isLive() ? "STRIPE" : "MOCK");
        subscription.setProviderSubscriptionId(providerSubscriptionId);
        subscription.setProviderCustomerId(providerCustomerId);
        subscription.setStatus("ACTIVE");
        subscription.setCurrentPeriodStart(periodStart);
        subscription.setCurrentPeriodEnd(periodEnd);
        subscription.setCancelAtPeriodEnd(cancelAtPeriodEnd);
        subscription.setUpdatedAt(Instant.now());

        subscriptionRepository.save(subscription);
    }

    private void updateStatus(String providerSubscriptionId, String status) {

        subscriptionRepository.findByProviderSubscriptionId(providerSubscriptionId)
                .ifPresent(subscription -> {
                    subscription.setStatus(status);
                    subscription.setUpdatedAt(Instant.now());
                    subscriptionRepository.save(subscription);
                });
    }

    private void recordInvoice(PaymentWebhookEvent event) {

        if (event.invoiceId() == null) {
            return;
        }

        // Already stored: invoice.paid can be delivered more than once.
        if (invoiceRepository.findByProviderInvoiceId(event.invoiceId()).isPresent()) {
            return;
        }

        // Matched to a user through the customer id on their subscription. An
        // invoice for a customer we have no subscription for is skipped rather
        // than attached to a guess - a payment history showing somebody else's
        // charge would be much worse than a missing line.
        Optional<Subscription> owner = subscriptionRepository.findAll().stream()
                .filter(subscription -> event.customerId() != null
                        && event.customerId().equals(subscription.getProviderCustomerId()))
                .findFirst();

        if (owner.isEmpty()) {
            log.warn("Invoice {} is for an unknown customer; not recording it.", event.invoiceId());
            return;
        }

        Invoice invoice = new Invoice();
        invoice.setUserId(owner.get().getUserId());
        invoice.setProviderInvoiceId(event.invoiceId());
        invoice.setAmountCents(event.amountCents() == null ? 0 : event.amountCents());
        invoice.setCurrency(event.currency() == null ? "USD" : event.currency());
        invoice.setStatus("PAID");
        invoice.setPaidAt(Instant.now());

        invoiceRepository.save(invoice);
    }

    // -----------------------------------------------------------------------
    // Small helpers
    // -----------------------------------------------------------------------

    private UUID requireUserId(PaymentWebhookEvent event) {

        if (event.userId() == null || event.userId().isBlank()) {
            // A configuration problem: the checkout session was created
            // without our metadata, so this payment cannot be matched to an
            // account. Loud, because somebody has paid and is not getting
            // what they paid for.
            throw new IllegalStateException("Billing event " + event.providerEventId()
                    + " carries no MindSpace user id. Check the checkout metadata.");
        }
        return UUID.fromString(event.userId());
    }

    private Plan requirePlan(PaymentWebhookEvent event) {

        if (event.planCode() != null && !event.planCode().isBlank()) {
            Optional<Plan> byCode = planRepository.findByCode(event.planCode());
            if (byCode.isPresent()) {
                return byCode.get();
            }
        }

        // Falls back to PREMIUM rather than throwing. Somebody has paid; the
        // right response to a missing plan code is to give them the paid tier
        // and log it, not to take their money and leave them on Free.
        log.error("Billing event {} has no usable plan code ({}). Falling back to PREMIUM.",
                event.providerEventId(), event.planCode());

        return planRepository.findByCode("PREMIUM")
                .orElseThrow(() -> new IllegalStateException("No PREMIUM plan is configured."));
    }

    private String currentPlanCode(UUID userId) {
        return subscriptionRepository.findLiveForUser(userId)
                .flatMap(subscription -> planRepository.findById(subscription.getPlanId()))
                .map(Plan::getCode)
                .orElse("FREE");
    }
}
