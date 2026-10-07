package com.mindspace.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the JSON limits on a plan, safely.
 *
 * <h2>Why every fallback here is the restrictive value</h2>
 *
 * <p>If a key is missing, misspelled, or the JSON will not parse, this class
 * returns the <b>Free plan</b> answer, not the generous one. That direction
 * matters: a bug that gives everybody unlimited access is a bug nobody reports
 * and that shows up as a bill, while a bug that limits a paying customer is
 * reported within the hour and can be fixed.
 *
 * <p>It never throws. A malformed plan row must not stop somebody from using
 * the product; it should quietly behave like the Free tier and log loudly.
 */
public final class PlanFeatures {

    private static final Logger log = LoggerFactory.getLogger(PlanFeatures.class);

    /** Keys used in the {@code features} JSON. Constants, to prevent typos. */
    public static final String CHATBOT_DAILY_MESSAGES = "chatbotDailyMessages";
    public static final String MOOD_HISTORY_DAYS = "moodHistoryDays";
    public static final String CONTENT_UPLOADS = "contentUploads";
    public static final String EXERCISE_LIBRARY_FULL = "exerciseLibraryFull";
    public static final String PRIORITY_BOOKING = "priorityBooking";
    public static final String EXPORT_DATA = "exportData";

    /**
     * The platform's cut of a practitioner's appointment fee, as a percentage.
     *
     * <p>On the practitioner listing plan rather than hardcoded, so changing
     * the commission is a data change with an audit trail rather than a deploy.
     */
    public static final String PLATFORM_FEE_PERCENT = "platformFeePercent";

    /**
     * Every key this class knows about.
     *
     * <p>Used by {@link PlanFeatureKeyValidator} at startup to shout about a
     * misspelled key in the plans table, which would otherwise be completely
     * silent. See that class for the bug this exists to prevent.
     */
    public static final java.util.Set<String> KNOWN_KEYS = java.util.Set.of(
            CHATBOT_DAILY_MESSAGES,
            MOOD_HISTORY_DAYS,
            CONTENT_UPLOADS,
            EXERCISE_LIBRARY_FULL,
            PRIORITY_BOOKING,
            EXPORT_DATA,
            PLATFORM_FEE_PERCENT);

    /** Written in the JSON to mean "no limit". */
    private static final int UNLIMITED_MARKER = -1;

    private final JsonNode featuresNode;

    private PlanFeatures(JsonNode featuresNode) {
        this.featuresNode = featuresNode;
    }

    /**
     * Parses a plan's features.
     *
     * @param plan may be null, meaning the user has no plan at all
     */
    public static PlanFeatures of(Plan plan, ObjectMapper objectMapper) {
        if (plan == null || plan.getFeatures() == null || plan.getFeatures().isBlank()) {
            return new PlanFeatures(objectMapper.createObjectNode());
        }
        try {
            return new PlanFeatures(objectMapper.readTree(plan.getFeatures()));
        } catch (Exception ex) {
            log.error("Plan {} has unreadable features JSON; treating it as the Free tier.",
                    plan.getCode());
            return new PlanFeatures(objectMapper.createObjectNode());
        }
    }

    /**
     * A numeric limit.
     *
     * @param key             which limit
     * @param restrictiveDefault used when the key is missing or not a number
     * @return the limit, or null for unlimited
     */
    public Integer limit(String key, int restrictiveDefault) {
        JsonNode value = featuresNode.get(key);

        if (value == null || !value.isNumber()) {
            return restrictiveDefault;
        }
        int limit = value.asInt();
        if (limit == UNLIMITED_MARKER) {
            return null;
        }
        return limit;
    }

    /**
     * A yes/no feature.
     *
     * <p>Defaults to false when absent, because a feature nobody has declared
     * should not be switched on by silence.
     */
    public boolean enabled(String key) {
        JsonNode value = featuresNode.get(key);
        return value != null && value.isBoolean() && value.asBoolean();
    }
}
