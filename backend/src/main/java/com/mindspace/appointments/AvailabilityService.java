package com.mindspace.appointments;

import com.mindspace.appointments.dto.AvailabilityRuleRequest;
import com.mindspace.appointments.dto.AvailableSlot;
import com.mindspace.appointments.dto.DayAvailability;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.psychiatrists.PsychiatristProfile;
import com.mindspace.psychiatrists.PsychiatristProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Turns a practitioner's working pattern into bookable slots on real dates.
 *
 * <h2>How a slot list is produced</h2>
 *
 * <p>For each date in the range:
 * <ol>
 *   <li>Find the weekly rules for that day of the week that are in force.</li>
 *   <li>Apply any one-off exceptions, which override the rules.</li>
 *   <li>Chop the resulting windows into slots of the rule's length.</li>
 *   <li>Mark slots that already have a booking, or are in the past.</li>
 * </ol>
 *
 * <p>Steps are separate methods on purpose. Slot generation is the code most
 * likely to be wrong in a subtle, timezone-shaped way, and separate methods can
 * be reasoned about and tested one at a time.
 *
 * <h2>The timezone rule, once</h2>
 *
 * <p>Rules are written in the practitioner's local time ("I work from 9"), and
 * slots are produced as {@link Instant}s. The conversion happens in exactly one
 * place, {@link #toInstant}, so there is one line to check when something is an
 * hour out.
 */
@Service
public class AvailabilityService {

    /**
     * The furthest ahead anyone can look, and therefore book.
     *
     * <p>A limit exists so a client cannot ask for ten years of slots in one
     * request and so patients are not booking sessions in 2029 that no
     * practitioner will honour.
     */
    private static final int MAX_DAYS_AHEAD = 60;

    private final AvailabilityRuleRepository availabilityRuleRepository;
    private final AvailabilityExceptionRepository availabilityExceptionRepository;
    private final AppointmentRepository appointmentRepository;
    private final PsychiatristProfileRepository psychiatristProfileRepository;

    public AvailabilityService(AvailabilityRuleRepository availabilityRuleRepository,
                               AvailabilityExceptionRepository availabilityExceptionRepository,
                               AppointmentRepository appointmentRepository,
                               PsychiatristProfileRepository psychiatristProfileRepository) {
        this.availabilityRuleRepository = availabilityRuleRepository;
        this.availabilityExceptionRepository = availabilityExceptionRepository;
        this.appointmentRepository = appointmentRepository;
        this.psychiatristProfileRepository = psychiatristProfileRepository;
    }

    // -----------------------------------------------------------------------
    // Reading the calendar
    // -----------------------------------------------------------------------

    /**
     * A practitioner's calendar between two dates.
     *
     * @param fromDate first day to include, in the practitioner's timezone
     * @param toDate   last day to include
     */
    @Transactional(readOnly = true)
    public List<DayAvailability> calendarFor(UUID psychiatristProfileId,
                                             LocalDate fromDate,
                                             LocalDate toDate) {

        PsychiatristProfile practitioner = loadApprovedPractitioner(psychiatristProfileId);
        ZoneId practitionerZone = zoneOf(practitioner.getTimezone());

        LocalDate today = LocalDate.now(practitionerZone);
        LocalDate firstDay = fromDate == null ? today : fromDate;
        LocalDate lastDay = toDate == null ? firstDay.plusDays(13) : toDate;

        // Clamp rather than reject. A client asking for too wide a range gets
        // as much as we will give, which is friendlier than an error and stops
        // one request from scanning a year of the diary.
        if (lastDay.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            lastDay = today.plusDays(MAX_DAYS_AHEAD);
        }
        if (lastDay.isBefore(firstDay)) {
            lastDay = firstDay;
        }

        List<AvailabilityRule> rules = availabilityRuleRepository
                .findByPsychiatristProfileIdOrderByDayOfWeekAscStartTimeAsc(psychiatristProfileId);

        List<AvailabilityException> exceptions = availabilityExceptionRepository
                .findByPsychiatristProfileIdAndExceptionDateBetween(
                        psychiatristProfileId, firstDay, lastDay);

        // Bookings for the whole window in one query, not one query per day.
        Instant windowStart = toInstant(firstDay, LocalTime.MIN, practitionerZone);
        Instant windowEnd = toInstant(lastDay.plusDays(1), LocalTime.MIN, practitionerZone);
        List<Appointment> existingBookings = appointmentRepository.findOccupyingSlots(
                psychiatristProfileId,
                AppointmentStatus.OCCUPYING_A_SLOT,
                windowStart,
                windowEnd);

        Map<LocalDate, List<AvailabilityException>> exceptionsByDate = groupExceptions(exceptions);

        List<DayAvailability> days = new ArrayList<>();
        for (LocalDate date = firstDay; !date.isAfter(lastDay); date = date.plusDays(1)) {
            days.add(buildDay(
                    date,
                    rules,
                    exceptionsByDate.getOrDefault(date, List.of()),
                    existingBookings,
                    practitionerZone,
                    practitioner.getSessionMinutes()));
        }
        return days;
    }

    /** One day's slots. */
    private DayAvailability buildDay(LocalDate date,
                                     List<AvailabilityRule> allRules,
                                     List<AvailabilityException> dayExceptions,
                                     List<Appointment> existingBookings,
                                     ZoneId practitionerZone,
                                     short defaultSessionMinutes) {

        String dayLabel = date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);

        // A whole-day block wins outright: no slots at all, whatever the rules
        // say. This is the "I'm on holiday" case and has to be absolute.
        for (AvailabilityException exception : dayExceptions) {
            if (!exception.isAvailable() && exception.coversWholeDay()) {
                return new DayAvailability(date, dayLabel, List.of(), false);
            }
        }

        List<AvailableSlot> slots = new ArrayList<>();

        for (AvailabilityRule rule : rulesForDate(allRules, date)) {
            slots.addAll(sliceIntoSlots(date, rule, practitionerZone));
        }

        // Extra hours opened by an exception, on top of the usual pattern.
        for (AvailabilityException exception : dayExceptions) {
            if (exception.isAvailable() && !exception.coversWholeDay()) {
                slots.addAll(sliceWindow(
                        date,
                        exception.getStartTime(),
                        exception.getEndTime(),
                        defaultSessionMinutes,
                        practitionerZone));
            }
        }

        List<AvailableSlot> marked = markUnavailable(
                slots, dayExceptions, existingBookings, practitionerZone);

        boolean anyAvailable = marked.stream().anyMatch(AvailableSlot::available);
        return new DayAvailability(date, dayLabel, marked, anyAvailable);
    }

    /**
     * The rules that apply on one date.
     *
     * <p>Two conditions: the day of the week has to match, and the date has to
     * fall inside the rule's effective period. The second is what lets a
     * practitioner say "from March I work Fridays too" without breaking every
     * booking already made under the old pattern.
     */
    private List<AvailabilityRule> rulesForDate(List<AvailabilityRule> allRules, LocalDate date) {

        // DayOfWeek.getValue() is 1 for Monday; our column is 0 for Monday.
        // The offset is here, once, rather than at each comparison.
        short columnDayOfWeek = (short) (date.getDayOfWeek().getValue() - 1);

        List<AvailabilityRule> applicable = new ArrayList<>();
        for (AvailabilityRule rule : allRules) {

            if (rule.getDayOfWeek() != columnDayOfWeek) {
                continue;
            }
            if (date.isBefore(rule.getEffectiveFrom())) {
                continue;
            }
            if (rule.getEffectiveTo() != null && date.isAfter(rule.getEffectiveTo())) {
                continue;
            }
            applicable.add(rule);
        }
        return applicable;
    }

    /** Chops one rule's window into back-to-back slots. */
    private List<AvailableSlot> sliceIntoSlots(LocalDate date,
                                               AvailabilityRule rule,
                                               ZoneId practitionerZone) {
        return sliceWindow(
                date,
                rule.getStartTime(),
                rule.getEndTime(),
                rule.getSlotMinutes(),
                zoneOf(rule.getTimezone()));
    }

    /**
     * Chops a start-to-end window into slots of a fixed length.
     *
     * <p>A slot is only produced if it fits entirely inside the window. A
     * practitioner working 09:00 to 17:30 in 50 minute slots gets slots up to
     * 16:40, and the last 40 minutes are left alone - not offered as a short
     * session that would overrun.
     */
    private List<AvailableSlot> sliceWindow(LocalDate date,
                                            LocalTime windowStart,
                                            LocalTime windowEnd,
                                            int slotMinutes,
                                            ZoneId zone) {

        List<AvailableSlot> slots = new ArrayList<>();

        if (windowStart == null || windowEnd == null || slotMinutes <= 0) {
            return slots;
        }

        LocalTime slotStart = windowStart;
        while (true) {
            LocalTime slotEnd = slotStart.plusMinutes(slotMinutes);

            // plusMinutes wraps past midnight, so a slot whose end is not after
            // its start has crossed into the next day. Stop there.
            if (!slotEnd.isAfter(slotStart)) {
                break;
            }
            if (slotEnd.isAfter(windowEnd)) {
                break;
            }

            slots.add(new AvailableSlot(
                    toInstant(date, slotStart, zone),
                    toInstant(date, slotEnd, zone),
                    true));

            slotStart = slotEnd;
        }
        return slots;
    }

    /**
     * Marks slots that cannot actually be booked.
     *
     * <p>Three reasons a slot is unavailable: it is in the past, an exception
     * blocks that part of the day, or somebody already has it.
     */
    private List<AvailableSlot> markUnavailable(List<AvailableSlot> slots,
                                                List<AvailabilityException> dayExceptions,
                                                List<Appointment> existingBookings,
                                                ZoneId practitionerZone) {

        Instant now = Instant.now();
        List<AvailableSlot> marked = new ArrayList<>();

        for (AvailableSlot slot : slots) {

            boolean available = true;

            if (!slot.startsAt().isAfter(now)) {
                available = false;
            }

            if (available) {
                for (AvailabilityException exception : dayExceptions) {
                    if (!exception.isAvailable() && !exception.coversWholeDay()
                            && overlapsException(slot, exception, practitionerZone)) {
                        available = false;
                        break;
                    }
                }
            }

            if (available) {
                for (Appointment booking : existingBookings) {
                    if (overlaps(slot.startsAt(), slot.endsAt(),
                            booking.getStartsAt(), booking.getEndsAt())) {
                        available = false;
                        break;
                    }
                }
            }

            marked.add(new AvailableSlot(slot.startsAt(), slot.endsAt(), available));
        }
        return marked;
    }

    private boolean overlapsException(AvailableSlot slot,
                                      AvailabilityException exception,
                                      ZoneId practitionerZone) {
        Instant blockStart = toInstant(
                exception.getExceptionDate(), exception.getStartTime(), practitionerZone);
        Instant blockEnd = toInstant(
                exception.getExceptionDate(), exception.getEndTime(), practitionerZone);
        return overlaps(slot.startsAt(), slot.endsAt(), blockStart, blockEnd);
    }

    /**
     * Whether two time ranges overlap.
     *
     * <p>The comparison is deliberately "starts before the other ends AND ends
     * after the other starts". Two sessions that merely touch - one ending at
     * 10:00, the next starting at 10:00 - do not overlap, which is exactly how
     * a back-to-back diary should behave. This matches the half-open range
     * semantics of the {@code tstzrange} used by the database constraint, so
     * Java and Postgres agree.
     */
    private boolean overlaps(Instant firstStart, Instant firstEnd,
                             Instant secondStart, Instant secondEnd) {
        return firstStart.isBefore(secondEnd) && firstEnd.isAfter(secondStart);
    }

    private Map<LocalDate, List<AvailabilityException>> groupExceptions(
            List<AvailabilityException> exceptions) {

        Map<LocalDate, List<AvailabilityException>> byDate = new HashMap<>();
        for (AvailabilityException exception : exceptions) {
            byDate.computeIfAbsent(exception.getExceptionDate(), key -> new ArrayList<>())
                    .add(exception);
        }
        return byDate;
    }

    // -----------------------------------------------------------------------
    // Editing the working pattern
    // -----------------------------------------------------------------------

    /**
     * Replaces a practitioner's whole weekly pattern.
     *
     * <p>Replace rather than merge. Merging needs the client to track which
     * rules exist and send updates and deletions, and getting that wrong leaves
     * a practitioner accepting bookings at hours they no longer work. Sending
     * the complete pattern makes the request describe the intended end state.
     *
     * <p>Existing bookings are untouched. Someone who has already booked
     * Thursday keeps their Thursday even if Thursday is removed from the
     * pattern - it is the practitioner's job to cancel it and say why.
     */
    @Transactional
    public List<AvailabilityRule> replaceWeeklyPattern(UUID practitionerUserId,
                                                       List<AvailabilityRuleRequest> requests) {

        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new ForbiddenException(
                        "Only a practitioner can set availability."));

        if (!practitioner.isApproved()) {
            throw new ForbiddenException(
                    "Your practitioner account is still being verified.");
        }

        for (AvailabilityRuleRequest request : requests) {
            if (!request.endTime().isAfter(request.startTime())) {
                throw new ConflictException("INVALID_TIME_RANGE",
                        "The end time has to be after the start time.");
            }
        }

        availabilityRuleRepository.deleteByPsychiatristProfileId(practitioner.getId());

        List<AvailabilityRule> saved = new ArrayList<>();
        for (AvailabilityRuleRequest request : requests) {
            AvailabilityRule rule = new AvailabilityRule();
            rule.setPsychiatristProfileId(practitioner.getId());
            rule.setDayOfWeek(request.dayOfWeek().shortValue());
            rule.setStartTime(request.startTime());
            rule.setEndTime(request.endTime());
            rule.setSlotMinutes(request.slotMinutes().shortValue());
            rule.setTimezone(practitioner.getTimezone());
            saved.add(availabilityRuleRepository.save(rule));
        }
        return saved;
    }

    /** A practitioner's current weekly pattern, by profile id. */
    @Transactional(readOnly = true)
    public List<AvailabilityRule> weeklyPatternFor(UUID psychiatristProfileId) {
        return availabilityRuleRepository
                .findByPsychiatristProfileIdOrderByDayOfWeekAscStartTimeAsc(psychiatristProfileId);
    }

    /**
     * The signed-in practitioner's own pattern, by their user id.
     *
     * <p>A separate method rather than making the caller look up their profile
     * id first. Practitioners have two ids - a user id and a profile id - and
     * passing the wrong one is an easy mistake that would silently return an
     * empty pattern rather than an error.
     */
    @Transactional(readOnly = true)
    public List<AvailabilityRule> weeklyPatternForUser(UUID practitionerUserId) {
        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new ForbiddenException("You don't have a practitioner profile."));
        return weeklyPatternFor(practitioner.getId());
    }

    /** Blocks out a day, or part of one. */
    @Transactional
    public AvailabilityException blockTime(UUID practitionerUserId,
                                           LocalDate date,
                                           LocalTime startTime,
                                           LocalTime endTime,
                                           String note) {

        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new ForbiddenException(
                        "Only a practitioner can change availability."));

        // The database requires both times or neither, so half a window is
        // rejected here with a message rather than as a constraint violation.
        if ((startTime == null) != (endTime == null)) {
            throw new ConflictException("INCOMPLETE_TIME_RANGE",
                    "Give both a start and an end time, or neither to block the whole day.");
        }

        AvailabilityException exception = new AvailabilityException();
        exception.setPsychiatristProfileId(practitioner.getId());
        exception.setExceptionDate(date);
        exception.setStartTime(startTime);
        exception.setEndTime(endTime);
        exception.setAvailable(false);
        exception.setNote(note);
        return availabilityExceptionRepository.save(exception);
    }

    // -----------------------------------------------------------------------
    // Shared helpers
    // -----------------------------------------------------------------------

    private PsychiatristProfile loadApprovedPractitioner(UUID psychiatristProfileId) {
        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findById(psychiatristProfileId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that practitioner."));

        if (!practitioner.isApproved()) {
            // Applicants must not appear bookable, even by direct id.
            throw new NotFoundException("We couldn't find that practitioner.");
        }
        return practitioner;
    }

    /**
     * The single place a local date and time become a moment in time.
     *
     * <p>Uses {@code atZone}, which resolves the two awkward cases the same way
     * Java's rules do: on a spring-forward day a non-existent local time moves
     * forward to the next valid one, and on an autumn-back day an ambiguous
     * local time takes the earlier of the two. Neither is perfect, both are
     * documented and consistent, and this is the only line in the product where
     * that decision is made.
     */
    private Instant toInstant(LocalDate date, LocalTime time, ZoneId zone) {
        return LocalDateTime.of(date, time).atZone(zone).toInstant();
    }

    /** Falls back to UTC rather than throwing on a bad timezone string. */
    private ZoneId zoneOf(String ianaTimeZone) {
        try {
            return ZoneId.of(ianaTimeZone);
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    /** Turns our 0-is-Monday column into a Java {@link DayOfWeek}. */
    public static DayOfWeek dayOfWeekFromColumn(short columnValue) {
        return DayOfWeek.of(columnValue + 1);
    }
}
