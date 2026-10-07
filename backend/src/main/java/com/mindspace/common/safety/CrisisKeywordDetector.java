package com.mindspace.common.safety;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Looks for language suggesting someone may be in crisis.
 *
 * <h2>What this is, and what it is not</h2>
 *
 * <p>This is a keyword check. It is not a risk assessment, it is not clever,
 * and it is not trying to be. Its entire job is to decide whether to put crisis
 * resources in front of someone and whether a human should look at what they
 * wrote.
 *
 * <p><b>It is deliberately biased towards false positives.</b> Showing a
 * helpline to somebody who did not need it costs them a moment's mild
 * annoyance. Missing somebody who did need it is the worst thing this product
 * could do. Every judgement call in this class is resolved in that direction.
 *
 * <p><b>It must never be the only safeguard.</b> Keyword matching misses
 * metaphor, sarcasm, other languages, deliberate misspelling, and the very
 * common case of somebody in serious trouble writing something entirely flat.
 * The crisis banner is therefore permanently visible in the app, not shown only
 * when this class fires.
 *
 * <h2>Why simple string matching</h2>
 *
 * <p>An earlier draft used regular expressions with word boundaries and
 * optional characters. It was shorter and it was unreadable, which for a safety
 * control is disqualifying: this is code that a clinician or a trust-and-safety
 * lead needs to be able to read, check, and add phrases to without a developer.
 * Plain lowercase substring matching is slower and obviously correct.
 */
@Component
public class CrisisKeywordDetector {

    /**
     * Phrases that trigger the urgent path.
     *
     * <p>Kept as whole phrases rather than single words on purpose. The single
     * word "die" appears in "I'd die for a coffee" and "my plant died"; the
     * phrase "want to die" almost never appears innocently. Phrases are what
     * keeps the false positive rate tolerable without lowering sensitivity to
     * the cases that matter.
     */
    private static final List<String> URGENT_PHRASES = List.of(
            "kill myself",
            "killing myself",
            "end my life",
            "ending my life",
            "take my own life",
            "want to die",
            "wish i was dead",
            "wish i were dead",
            "better off dead",
            "no reason to live",
            "nothing to live for",
            "suicidal",
            "suicide",
            "hurt myself",
            "hurting myself",
            "harm myself",
            "cut myself",
            "cutting myself",
            "overdose",
            "not be here anymore",
            "not want to be here",
            "goodbye everyone",
            "final goodbye"
    );

    /**
     * Phrases suggesting distress without immediate danger.
     *
     * <p>These show the support banner. They do not hold content for review,
     * because "I can't cope" is something people should be able to say out loud
     * in a mental health community without their post disappearing into a
     * queue. Silencing that would teach people to write less honestly, which
     * makes everyone less safe.
     */
    private static final List<String> ELEVATED_PHRASES = List.of(
            "can't cope",
            "cant cope",
            "can't go on",
            "cant go on",
            "give up",
            "giving up",
            "hopeless",
            "worthless",
            "no way out",
            "hate myself",
            "self harm",
            "self-harm",
            "panic attack",
            "breaking down",
            "falling apart"
    );

    /**
     * Checks a piece of text.
     *
     * @param text anything a user wrote: a post, a comment, a mood note, a
     *             chatbot message. Null or blank is safe to pass.
     */
    public CrisisSignal check(String text) {

        if (text == null || text.isBlank()) {
            return CrisisSignal.none();
        }

        // Lowercased once, up front. Matching is case-insensitive because
        // "KILL MYSELF" and "kill myself" obviously need the same response, and
        // people in distress do not type carefully.
        //
        // Locale.ROOT rather than the default locale: in a Turkish locale,
        // lowercasing "I" produces a dotless i, which would stop phrases
        // starting with "I" from ever matching. That is a real bug that has
        // broken real safety filters.
        String lowercased = text.toLowerCase(Locale.ROOT);

        List<String> urgentMatches = findMatches(lowercased, URGENT_PHRASES);
        if (!urgentMatches.isEmpty()) {
            return new CrisisSignal(CrisisLevel.URGENT, urgentMatches);
        }

        List<String> elevatedMatches = findMatches(lowercased, ELEVATED_PHRASES);
        if (!elevatedMatches.isEmpty()) {
            return new CrisisSignal(CrisisLevel.ELEVATED, elevatedMatches);
        }

        return CrisisSignal.none();
    }

    /** Every phrase from the list that appears in the text. */
    private List<String> findMatches(String lowercasedText, List<String> phrases) {
        List<String> matches = new ArrayList<>();
        for (String phrase : phrases) {
            if (lowercasedText.contains(phrase)) {
                matches.add(phrase);
            }
        }
        return matches;
    }
}
