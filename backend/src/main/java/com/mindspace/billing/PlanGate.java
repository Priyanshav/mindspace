package com.mindspace.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mindspace.common.error.ConflictException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * The one place that answers "is this user allowed this much?".
 *
 * <h2>Why every limit check goes through here</h2>
 *
 * <p>Plan limits are the kind of rule that gets copied. One check in the
 * chatbot, another in the upload handler, a third in the export button - and
 * then the Free plan's chatbot allowance is raised and one of the three still
 * says ten. Worse, one of the three is written the wrong way round and lets
 * everybody through.
 *
 * <p>So there is one class, its methods are named after the thing being
 * limited, and the answer for a user with no subscription at all is the Free
 * plan, never "unlimited".
 *
 * <p>The methods throw rather than returning a boolean, so a caller cannot
 * forget to check the result - the same reasoning as
 * {@link com.mindspace.security.OwnershipGuard}.
 */
@Service
public class PlanGate {

    /**
     * The Free plan's chatbot allowance, used when nothing else is known.
     *
     * <p>Hardcoded as a last resort for the case where even the FREE plan row
     * is missing from the database. Ten messages a day is enough to try the
     * feature and not enough to be worth abusing.
     */
    private static final int FALLBACK_CHATBOT_DAILY_MESSAGES = 10;

    /** The Free plan's mood history window, in days. */
    private static final int FALLBACK_MOOD_HISTORY_DAYS = 14;

    private final SubscriptionRepository subscriptionRepository;
    private final PlanRepository planRepository;
    private final ObjectMapper objectMapper;

    public PlanGate(SubscriptionRepository subscriptionRepository,
                    PlanRepository planRepository,
                    ObjectMapper objectMapper) {
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.objectMapper = objectMapper;
    }

    // -----------------------------------------------------------------------
    // Working out which plan applies
    // -----------------------------------------------------------------------

    /**
     * The plan a user is on.
     *
     * <p>Falls back to the FREE plan row, and then to no plan at all. Both
     * fallbacks lead to the restrictive answers in {@link PlanFeatures}, so a
     * missing subscription can never accidentally mean unlimited.
     */
    @Transactional(readOnly = true)
    public Plan planFor(UUID userId) {

        Optional<Subscription> live = subscriptionRepository.findLiveForUser(userId);

        if (live.isPresent()) {
            Optional<Plan> plan = planRepository.findById(live.get().getPlanId());
            if (plan.isPresent()) {
                return plan.get();
            }
        }

        // No subscription, or a subscription pointing at a deleted plan.
        return planRepository.findByCode("FREE").orElse(null);
    }

    /** The parsed limits for a user's plan. */
    @Transactional(readOnly = true)
    public PlanFeatures featuresFor(UUID userId) {
        return PlanFeatures.of(planFor(userId), objectMapper);
    }

    // -----------------------------------------------------------------------
    // The individual limits
    // -----------------------------------------------------------------------

    /**
     * How many chatbot messages this user gets per day.
     *
     * @return the limit, or null for unlimited
     */
    @Transactional(readOnly = true)
    public Integer chatbotDailyMessageLimit(UUID userId) {
        return featuresFor(userId).limit(
                PlanFeatures.CHATBOT_DAILY_MESSAGES, FALLBACK_CHATBOT_DAILY_MESSAGES);
    }

    /**
     * Refuses the request if the user is at their daily chatbot limit.
     *
     * @param messagesUsedToday how many they have already sent today
     */
    public void requireChatbotAllowance(UUID userId, int messagesUsedToday) {

        Integer limit = chatbotDailyMessageLimit(userId);
        if (limit == null) {
            return; // Unlimited.
        }

        if (messagesUsedToday >= limit) {
            throw new ConflictException("PLAN_LIMIT_REACHED",
                    "You've used your " + limit + " assistant messages for today. "
                            + "They reset tomorrow, or you can upgrade for unlimited messages.");
        }
    }

    /**
     * How far back a user may look at their own mood history.
     *
     * <p>Note what this limit does <b>not</b> do: it never stops somebody
     * recording a mood, and it never deletes anything. Their history is all
     * still there, and it all comes back if they upgrade. Charging for the
     * ability to write down how you feel would be indefensible on a product
     * like this; charging for long-term trend analysis is a normal thing to
     * sell. That line is drawn here.
     *
     * @return the window in days, or null for unlimited
     */
    @Transactional(readOnly = true)
    public Integer moodHistoryDayLimit(UUID userId) {
        return featuresFor(userId).limit(
                PlanFeatures.MOOD_HISTORY_DAYS, FALLBACK_MOOD_HISTORY_DAYS);
    }

    /** How many pieces of content a user may upload. Null means unlimited. */
    @Transactional(readOnly = true)
    public Integer contentUploadLimit(UUID userId) {
        return featuresFor(userId).limit(PlanFeatures.CONTENT_UPLOADS, 0);
    }

    /** Refuses the upload if the user has reached their allowance. */
    public void requireContentUploadAllowance(UUID userId, long uploadsSoFar) {

        Integer limit = contentUploadLimit(userId);
        if (limit == null) {
            return;
        }

        if (limit == 0) {
            throw new ConflictException("PLAN_UPGRADE_REQUIRED",
                    "Uploading videos and music is a Premium feature.");
        }

        if (uploadsSoFar >= limit) {
            throw new ConflictException("PLAN_LIMIT_REACHED",
                    "You've used all " + limit + " uploads on your plan.");
        }
    }

    /** Whether the user may export their data. */
    @Transactional(readOnly = true)
    public boolean canExportData(UUID userId) {
        return featuresFor(userId).enabled(PlanFeatures.EXPORT_DATA);
    }
}
