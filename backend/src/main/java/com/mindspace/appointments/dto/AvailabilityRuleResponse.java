package com.mindspace.appointments.dto;

import java.util.UUID;

/**
 * One line of a practitioner's weekly working pattern.
 *
 * <p>This used to be an inline {@code Map.of(...)} built in the controller.
 * That made it invisible to the TypeScript generator, so the frontend had to
 * describe it as {@code Record<string, unknown>} and cast its way through -
 * meaning a renamed key would have been a runtime blank rather than a
 * compile error. It is a record now for the same reason every other response
 * is one.
 *
 * <p>The times are wall-clock strings such as "09:00", deliberately not
 * instants. A practitioner works "nine in the morning" whatever the clocks
 * are doing, so the pattern stores local time plus the zone it belongs to and
 * lets the booking code resolve the two into real moments. Storing instants
 * here would silently shift someone's whole week twice a year.
 *
 * @param id          the rule id, needed to edit or delete this one line
 * @param dayOfWeek   0 for Monday through 6 for Sunday, matching
 *                    java.time.DayOfWeek minus one
 * @param startTime   when they start, on their own clock, as "HH:mm"
 * @param endTime     when they finish, on their own clock, as "HH:mm"
 * @param slotMinutes how long one session is, so the UI can show how many
 *                    appointments this line actually creates
 * @param timezone    the IANA zone the two times are written in
 */
public record AvailabilityRuleResponse(
        UUID id,
        int dayOfWeek,
        String startTime,
        String endTime,
        int slotMinutes,
        String timezone
) {
}
