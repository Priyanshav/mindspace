package com.mindspace.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The crisis helplines shown to users.
 *
 * <h2>VERIFY THIS LIST BEFORE LAUNCH, AND RE-VERIFY IT EVERY QUARTER</h2>
 *
 * <p>These numbers were correct to the best of the author's knowledge when
 * written, and that is not a good enough standard for the one page in this
 * product that somebody might open at the worst moment of their life. Helplines
 * merge, renumber and close. Before this platform accepts a real signup, every
 * entry below must be dialled by a human, and that check must be repeated on a
 * schedule and owned by a named person. It is on the launch checklist for
 * exactly that reason.
 *
 * <h2>Why these are constants in Java and not rows in a table</h2>
 *
 * <p>Same reasoning as {@link com.mindspace.chat.ChatPrompts}, and it is worth
 * spelling out because "put it in the database so admins can edit it" is the
 * normal instinct and it is wrong here.
 *
 * <ul>
 *   <li><b>It must be reviewable.</b> A change to a crisis number is a change
 *       to a safety control. In code it arrives as a pull request that somebody
 *       has to approve. In a table it is one admin, one text box, no review,
 *       and a typo that sends people to a dead line.</li>
 *   <li><b>It must survive a bad day.</b> This endpoint has to answer when the
 *       database is unreachable, mid-migration, or under load. Constants in the
 *       running process have no such dependency. A crisis page that returns 503
 *       because Postgres is busy is unacceptable in a way that a broken feed
 *       simply is not.</li>
 * </ul>
 *
 * <p>The cost of this decision is that adding a country needs a deploy. That is
 * the right trade, and it is a small cost on a list that changes a few times a
 * year.
 */
public final class CrisisResources {

    private CrisisResources() {
    }

    /** Marks a service that will help anybody, wherever they are. */
    public static final String INTERNATIONAL = "INT";

    /**
     * Services that help anyone, anywhere.
     *
     * <p>Always included in the response, in addition to anything matching the
     * user's country. Someone travelling, someone whose profile country is
     * wrong, and someone from a country not on this list must all still get
     * something usable rather than an empty page.
     */
    private static final List<CrisisResource> INTERNATIONAL_RESOURCES = List.of(
            new CrisisResource(
                    "Find A Helpline",
                    INTERNATIONAL,
                    null,
                    null,
                    "https://findahelpline.com",
                    "Always available",
                    "Free, confidential helplines in over 130 countries. "
                            + "Pick your country and it shows you who to contact right now."),
            new CrisisResource(
                    "International Association for Suicide Prevention",
                    INTERNATIONAL,
                    null,
                    null,
                    "https://www.iasp.info/crisis-centres-helplines/",
                    "Always available",
                    "A directory of crisis centres worldwide.")
    );

    /**
     * Country-specific services.
     *
     * <p>Written out one per country rather than loaded from a file, so that
     * the diff on a change shows exactly which number moved.
     */
    private static final List<CrisisResource> COUNTRY_RESOURCES = List.of(

            // --- India ---
            new CrisisResource(
                    "Tele-MANAS",
                    "IN",
                    "14416",
                    null,
                    "https://telemanas.mohfw.gov.in",
                    "24 hours, every day",
                    "India's national mental health helpline, in 20 languages. "
                            + "Free to call."),
            new CrisisResource(
                    "AASRA",
                    "IN",
                    "+91 9820466726",
                    null,
                    "http://www.aasra.info",
                    "24 hours, every day",
                    "Confidential support for anyone in distress or feeling suicidal."),
            new CrisisResource(
                    "Vandrevala Foundation",
                    "IN",
                    "1860 2662 345",
                    null,
                    "https://www.vandrevalafoundation.com",
                    "24 hours, every day",
                    "Free counselling by phone and WhatsApp."),

            // --- United States ---
            new CrisisResource(
                    "988 Suicide & Crisis Lifeline",
                    "US",
                    "988",
                    "Text 988",
                    "https://988lifeline.org",
                    "24 hours, every day",
                    "Free, confidential support for anyone in distress. "
                            + "Call or text 988, or chat online."),
            new CrisisResource(
                    "Crisis Text Line",
                    "US",
                    null,
                    "Text HOME to 741741",
                    "https://www.crisistextline.org",
                    "24 hours, every day",
                    "Talk to a trained crisis counsellor by text, if speaking "
                            + "out loud feels like too much."),

            // --- United Kingdom ---
            new CrisisResource(
                    "Samaritans",
                    "GB",
                    "116 123",
                    null,
                    "https://www.samaritans.org",
                    "24 hours, every day",
                    "Free to call from any phone. You do not have to be "
                            + "suicidal to ring them."),
            new CrisisResource(
                    "Shout",
                    "GB",
                    null,
                    "Text SHOUT to 85258",
                    "https://giveusashout.org",
                    "24 hours, every day",
                    "A free, confidential text service for anyone in crisis."),

            // --- Ireland ---
            new CrisisResource(
                    "Samaritans Ireland",
                    "IE",
                    "116 123",
                    null,
                    "https://www.samaritans.org/ireland/",
                    "24 hours, every day",
                    "Free to call, day or night."),

            // --- Canada ---
            new CrisisResource(
                    "9-8-8 Suicide Crisis Helpline",
                    "CA",
                    "988",
                    "Text 988",
                    "https://988.ca",
                    "24 hours, every day",
                    "Free support in English and French, by call or text."),

            // --- Australia ---
            new CrisisResource(
                    "Lifeline Australia",
                    "AU",
                    "13 11 14",
                    "Text 0477 13 11 14",
                    "https://www.lifeline.org.au",
                    "24 hours, every day",
                    "Crisis support and suicide prevention, by phone, text or chat."),

            // --- Germany ---
            new CrisisResource(
                    "Telefonseelsorge",
                    "DE",
                    "0800 111 0 111",
                    null,
                    "https://www.telefonseelsorge.de",
                    "24 hours, every day",
                    "Free and anonymous counselling by phone and chat."),

            // --- New Zealand ---
            new CrisisResource(
                    "1737 Need to Talk?",
                    "NZ",
                    "1737",
                    "Text 1737",
                    "https://1737.org.nz",
                    "24 hours, every day",
                    "Free call or text to talk with a trained counsellor.")
    );

    /**
     * The resources to show somebody, given their country.
     *
     * <p>Country matches come first, then the international ones. That order is
     * deliberate: a local number that is free to dial is more use than a
     * website, and people read from the top.
     *
     * @param countryCode an ISO alpha-2 code, or null if we do not know
     */
    public static List<CrisisResource> forCountry(String countryCode) {

        List<CrisisResource> results = new ArrayList<>();

        if (countryCode != null && !countryCode.isBlank()) {
            // Locale.ROOT for the same reason as everywhere else in this
            // codebase: locale-sensitive case conversion has surprising
            // results in Turkish and must never affect matching.
            String normalised = countryCode.trim().toUpperCase(Locale.ROOT);

            for (CrisisResource resource : COUNTRY_RESOURCES) {
                if (resource.countryCode().equals(normalised)) {
                    results.add(resource);
                }
            }
        }

        results.addAll(INTERNATIONAL_RESOURCES);
        return results;
    }

    /** Every country we have entries for, so the UI can offer a picker. */
    public static List<String> countriesCovered() {
        List<String> codes = new ArrayList<>();
        for (CrisisResource resource : COUNTRY_RESOURCES) {
            if (!codes.contains(resource.countryCode())) {
                codes.add(resource.countryCode());
            }
        }
        return codes;
    }
}
