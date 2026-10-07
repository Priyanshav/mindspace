package com.mindspace.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Shouts at startup if the plans table contains a limit nobody reads.
 *
 * <h2>The bug this exists to catch</h2>
 *
 * <p>{@link PlanFeatures} is written to be safe rather than strict: a key it
 * cannot find returns the Free tier answer. That is the right behaviour at
 * runtime - a typo in one plan row must not take the product down - but it
 * means a misspelled key is <b>completely silent</b>. Nothing throws, nothing
 * logs, no page breaks. The only symptom is that paying customers quietly get
 * free limits.
 *
 * <p>That is not hypothetical. The seed data for this platform originally said
 * {@code chatbotMessagesPerDay} while the code read
 * {@code chatbotDailyMessages}, and {@code moodHistoryWeeks} while the code
 * read {@code moodHistoryDays}. Every Premium subscriber would have been
 * charged $9 a month for the Free tier's ten messages and fortnight of history.
 * It was found by reading the two files side by side, which is not a reliable
 * way to find anything.
 *
 * <p>So this class closes the loop. It runs once, after startup, compares every
 * active plan's keys against {@link PlanFeatures#KNOWN_KEYS}, and logs an ERROR
 * naming the plan and the key.
 *
 * <h2>Why it logs rather than refusing to start</h2>
 *
 * <p>Unlike the missing storage bucket, which loses data silently and forever,
 * this is recoverable: the plan gives out the wrong limits until somebody fixes
 * one row, and no data is damaged. Refusing to boot would mean a bad row in the
 * plans table could take the whole platform offline, including the crisis
 * resources page. A loud error and a working platform is the right balance
 * here. The log line is on the deployment checklist.
 */
@Component
public class PlanFeatureKeyValidator {

    private static final Logger log = LoggerFactory.getLogger(PlanFeatureKeyValidator.class);

    private final PlanRepository planRepository;
    private final ObjectMapper objectMapper;

    public PlanFeatureKeyValidator(PlanRepository planRepository, ObjectMapper objectMapper) {
        this.planRepository = planRepository;
        this.objectMapper = objectMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void checkEveryPlan() {

        List<String> problems = new ArrayList<>();

        for (Plan plan : planRepository.findAll()) {
            problems.addAll(unknownKeysIn(plan));
        }

        if (problems.isEmpty()) {
            log.info("Plan limits check: all plan feature keys are recognised.");
            return;
        }

        log.error("""
                  PLAN LIMITS ARE MISCONFIGURED. The keys below are in the plans table but \
                  are not read by any code, so those limits are NOT being applied and the \
                  affected plans are silently falling back to Free tier behaviour:

                  {}

                  Fix the plans table to use the constants in PlanFeatures.java.\
                  """,
                String.join("\n", problems));
    }

    /** Keys present on this plan that no code reads. */
    private List<String> unknownKeysIn(Plan plan) {

        List<String> unknown = new ArrayList<>();

        if (plan.getFeatures() == null || plan.getFeatures().isBlank()) {
            return unknown;
        }

        JsonNode features;
        try {
            features = objectMapper.readTree(plan.getFeatures());
        } catch (Exception ex) {
            unknown.add("  - plan " + plan.getCode() + ": its features JSON will not parse");
            return unknown;
        }

        Iterator<String> keys = features.fieldNames();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!PlanFeatures.KNOWN_KEYS.contains(key)) {
                unknown.add("  - plan " + plan.getCode() + ": unknown key \"" + key + "\"");
            }
        }
        return unknown;
    }
}
