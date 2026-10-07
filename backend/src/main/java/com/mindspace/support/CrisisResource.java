package com.mindspace.support;

/**
 * One crisis helpline or support service.
 *
 * <p>Every field is something a person in distress needs in order to actually
 * make contact, which is why {@code hours} is here and is not optional. "Call
 * this number" is useless at 3am if the line closed at six, and a person who
 * rings an unanswered crisis line at 3am is worse off than before they tried.
 *
 * @param name        the service's own name for itself
 * @param countryCode ISO 3166-1 alpha-2, or "INT" for services that help
 *                    anyone anywhere
 * @param phone       the number to call, already formatted for that country,
 *                    or null if the service is text or web only
 * @param sms         how to reach it by text, for example "Text HOME to
 *                    741741", or null
 * @param webUrl      a page with more ways to get help, or null
 * @param hours       when it is answered, in plain words
 * @param description one line on who it is for
 */
public record CrisisResource(
        String name,
        String countryCode,
        String phone,
        String sms,
        String webUrl,
        String hours,
        String description
) {
}
