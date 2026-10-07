package com.mindspace.mood;

import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.common.time.UserClock;
import com.mindspace.mood.dto.LogMoodRequest;
import com.mindspace.mood.dto.MoodEntryResponse;
import com.mindspace.mood.dto.MoodInsightsResponse;
import com.mindspace.mood.dto.MoodShareResponse;
import com.mindspace.mood.dto.WeeklyMoodDay;
import com.mindspace.mood.dto.WeeklyMoodResponse;
import com.mindspace.psychiatrists.PsychiatristProfile;
import com.mindspace.psychiatrists.PsychiatristProfileRepository;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Daily mood check-ins, the weekly graph, and sharing with a practitioner.
 *
 * <h2>The two rules that shape this whole class</h2>
 *
 * <p><b>1. One check-in per day, in the user's own day.</b> Every date here
 * comes from {@link UserClock} using the user's stored timezone, never from the
 * server's clock. A user in Kolkata logging at 00:30 must get today, not
 * yesterday. The database enforces the uniqueness; this class produces a
 * friendly error before the database has to.
 *
 * <p><b>2. Mood data is private by default.</b> A patient's entries are visible
 * to that patient. A practitioner sees them only while an explicit, current
 * share grant exists, and every such read is written to the audit log.
 * Administrators cannot read them at all - there is no admin permission that
 * grants it, and no override in this class.
 */
@Service
public class MoodService {

    /**
     * How far back the streak calculation looks: two years of days.
     *
     * <p>A cap exists because the alternative is loading a user's entire
     * history to count a streak, which gets slower every day they use the
     * product. Two years is far longer than any streak anyone will notice.
     */
    private static final int STREAK_LOOKBACK_DAYS = 730;

    private final MoodEntryRepository moodEntryRepository;
    private final MoodShareGrantRepository moodShareGrantRepository;
    private final PsychiatristProfileRepository psychiatristProfileRepository;
    private final UserRepository userRepository;
    private final UserClock userClock;
    private final AuditLogWriter auditLogWriter;

    public MoodService(MoodEntryRepository moodEntryRepository,
                       MoodShareGrantRepository moodShareGrantRepository,
                       PsychiatristProfileRepository psychiatristProfileRepository,
                       UserRepository userRepository,
                       UserClock userClock,
                       AuditLogWriter auditLogWriter) {
        this.moodEntryRepository = moodEntryRepository;
        this.moodShareGrantRepository = moodShareGrantRepository;
        this.psychiatristProfileRepository = psychiatristProfileRepository;
        this.userRepository = userRepository;
        this.userClock = userClock;
        this.auditLogWriter = auditLogWriter;
    }

    // -----------------------------------------------------------------------
    // Logging today's mood
    // -----------------------------------------------------------------------

    /**
     * Records today's check-in.
     *
     * <p>Refuses if today is already logged, rather than silently overwriting.
     * An overwrite would mean a double-tap quietly replaced whatever the user
     * wrote the first time. Editing is a separate, deliberate action - see
     * {@link #updateTodaysEntry}.
     */
    @Transactional
    public MoodEntryResponse logTodaysMood(UUID userId, LogMoodRequest request) {

        LocalDate today = todayFor(userId);

        Optional<MoodEntry> existing = moodEntryRepository.findByUserIdAndEntryDate(userId, today);
        if (existing.isPresent()) {
            throw new ConflictException("MOOD_ALREADY_LOGGED",
                    "You've already checked in today. You can edit today's entry instead.");
        }

        MoodEntry entry = new MoodEntry();
        entry.setUserId(userId);
        entry.setEntryDate(today);
        entry.setMoodScore(request.moodScore().shortValue());
        entry.setNote(blankToNull(request.note()));
        moodEntryRepository.save(entry);

        // The audit row records that a check-in happened and its date. It does
        // NOT record the score or the note. An audit log is read by staff, and
        // copying private health data into it would create a second, less
        // protected copy of the thing we are trying to protect.
        auditLogWriter.record(userId, AuditActions.MOOD_ENTRY_CREATED, "MOOD_ENTRY", entry.getId(),
                null, Map.of("entryDate", today.toString()), null);

        return toResponse(entry);
    }

    /**
     * Edits today's check-in.
     *
     * <p>Only today's. Earlier entries are deliberately immutable: a mood
     * history that can be rewritten afterwards is no use to the person reading
     * it back, and no use at all to a clinician. Someone changing how they felt
     * three weeks ago is not correcting a typo.
     */
    @Transactional
    public MoodEntryResponse updateTodaysEntry(UUID userId, LogMoodRequest request) {

        LocalDate today = todayFor(userId);

        MoodEntry entry = moodEntryRepository.findByUserIdAndEntryDate(userId, today)
                .orElseThrow(() -> new NotFoundException(
                        "You haven't checked in today yet."));

        entry.setMoodScore(request.moodScore().shortValue());
        entry.setNote(blankToNull(request.note()));
        entry.setUpdatedAt(Instant.now());
        moodEntryRepository.save(entry);

        auditLogWriter.record(userId, AuditActions.MOOD_ENTRY_UPDATED, "MOOD_ENTRY", entry.getId(),
                null, Map.of("entryDate", today.toString()), null);

        return toResponse(entry);
    }

    /** Today's entry, or empty if the user has not checked in yet. */
    @Transactional(readOnly = true)
    public Optional<MoodEntryResponse> todaysEntry(UUID userId) {
        return moodEntryRepository.findByUserIdAndEntryDate(userId, todayFor(userId))
                .map(this::toResponse);
    }

    // -----------------------------------------------------------------------
    // The weekly graph
    // -----------------------------------------------------------------------

    /**
     * One Monday-to-Sunday week, always seven days long.
     *
     * @param anyDateInWeek any date in the week you want; null means this week
     */
    @Transactional(readOnly = true)
    public WeeklyMoodResponse weekFor(UUID userId, LocalDate anyDateInWeek) {

        LocalDate today = todayFor(userId);
        LocalDate referenceDate = anyDateInWeek == null ? today : anyDateInWeek;

        LocalDate weekStart = userClock.startOfWeek(referenceDate);
        LocalDate weekEnd = userClock.endOfWeek(referenceDate);

        List<MoodEntry> entries = moodEntryRepository
                .findByUserIdAndEntryDateBetweenOrderByEntryDateAsc(userId, weekStart, weekEnd);

        return buildWeek(weekStart, weekEnd, entries, today);
    }

    /**
     * Turns a list of entries into seven ordered days.
     *
     * <p>The entries are indexed by date first, then we walk Monday to Sunday
     * and look each day up. Walking the seven days rather than the entries is
     * what guarantees a gap appears for a day with no check-in: the loop runs
     * seven times whatever the data looks like.
     */
    private WeeklyMoodResponse buildWeek(LocalDate weekStart,
                                         LocalDate weekEnd,
                                         List<MoodEntry> entries,
                                         LocalDate today) {

        Map<LocalDate, MoodEntry> entriesByDate = new HashMap<>();
        for (MoodEntry entry : entries) {
            entriesByDate.put(entry.getEntryDate(), entry);
        }

        List<WeeklyMoodDay> days = new ArrayList<>();
        int scoreTotal = 0;
        int daysLogged = 0;

        for (int dayOffset = 0; dayOffset < 7; dayOffset++) {
            LocalDate date = weekStart.plusDays(dayOffset);
            MoodEntry entry = entriesByDate.get(date);

            String dayLabel = date.getDayOfWeek()
                    .getDisplayName(TextStyle.SHORT, Locale.ENGLISH);

            if (entry == null) {
                days.add(new WeeklyMoodDay(
                        date, dayLabel, null, null, null,
                        date.equals(today),
                        date.isAfter(today)));
            } else {
                int score = entry.getMoodScore();
                scoreTotal += score;
                daysLogged++;
                days.add(new WeeklyMoodDay(
                        date, dayLabel, score, MoodScale.labelFor(score), entry.getNote(),
                        date.equals(today),
                        false));
            }
        }

        Double average = daysLogged == 0 ? null : roundToOneDecimal((double) scoreTotal / daysLogged);

        // No "next week" link once it would point into the future. There is
        // nothing to see there and it invites the user to page forward forever.
        LocalDate nextWeekStart = weekStart.plusWeeks(1);
        if (nextWeekStart.isAfter(today)) {
            nextWeekStart = null;
        }

        return new WeeklyMoodResponse(
                weekStart, weekEnd, days, average, daysLogged,
                weekStart.minusWeeks(1), nextWeekStart);
    }

    // -----------------------------------------------------------------------
    // Insights
    // -----------------------------------------------------------------------

    /** The summary numbers shown above the graph. */
    @Transactional(readOnly = true)
    public MoodInsightsResponse insightsFor(UUID userId) {

        LocalDate today = todayFor(userId);

        List<LocalDate> recentDates = moodEntryRepository.findRecentEntryDates(
                userId, PageRequest.of(0, STREAK_LOOKBACK_DAYS));

        Double thisWeek = averageForWeek(userId, today);
        Double lastWeek = averageForWeek(userId, today.minusWeeks(1));

        Double change = null;
        if (thisWeek != null && lastWeek != null) {
            change = roundToOneDecimal(thisWeek - lastWeek);
        }

        return new MoodInsightsResponse(
                moodEntryRepository.countByUserId(userId),
                currentStreak(recentDates, today),
                longestStreak(recentDates),
                thisWeek,
                lastWeek,
                change);
    }

    private Double averageForWeek(UUID userId, LocalDate anyDateInWeek) {
        List<MoodEntry> entries = moodEntryRepository
                .findByUserIdAndEntryDateBetweenOrderByEntryDateAsc(
                        userId,
                        userClock.startOfWeek(anyDateInWeek),
                        userClock.endOfWeek(anyDateInWeek));

        if (entries.isEmpty()) {
            return null;
        }

        int total = 0;
        for (MoodEntry entry : entries) {
            total += entry.getMoodScore();
        }
        return roundToOneDecimal((double) total / entries.size());
    }

    /**
     * Consecutive days logged, counting back from today.
     *
     * <p>A streak survives a day that has not finished yet. If the user logged
     * yesterday but not yet today, the streak still stands - the day is not
     * over. Breaking it at midnight would punish someone for checking in in the
     * evening rather than the morning, and this feature is meant to encourage
     * the habit, not police it.
     *
     * @param sortedDatesNewestFirst entry dates, newest first, no duplicates
     */
    private int currentStreak(List<LocalDate> sortedDatesNewestFirst, LocalDate today) {

        if (sortedDatesNewestFirst.isEmpty()) {
            return 0;
        }

        LocalDate mostRecent = sortedDatesNewestFirst.get(0);

        // More than one day ago means the streak is already broken.
        if (mostRecent.isBefore(today.minusDays(1))) {
            return 0;
        }

        int streak = 1;
        LocalDate expectedNext = mostRecent.minusDays(1);

        for (int index = 1; index < sortedDatesNewestFirst.size(); index++) {
            if (sortedDatesNewestFirst.get(index).equals(expectedNext)) {
                streak++;
                expectedNext = expectedNext.minusDays(1);
            } else {
                break; // A gap. The streak ends here.
            }
        }
        return streak;
    }

    /** The longest run of consecutive days anywhere in the loaded history. */
    private int longestStreak(List<LocalDate> sortedDatesNewestFirst) {

        if (sortedDatesNewestFirst.isEmpty()) {
            return 0;
        }

        int longest = 1;
        int currentRun = 1;

        for (int index = 1; index < sortedDatesNewestFirst.size(); index++) {
            LocalDate newer = sortedDatesNewestFirst.get(index - 1);
            LocalDate older = sortedDatesNewestFirst.get(index);

            if (older.equals(newer.minusDays(1))) {
                currentRun++;
                if (currentRun > longest) {
                    longest = currentRun;
                }
            } else {
                currentRun = 1;
            }
        }
        return longest;
    }

    // -----------------------------------------------------------------------
    // Sharing with a practitioner
    // -----------------------------------------------------------------------

    /** Who this patient currently shares their mood history with. */
    @Transactional(readOnly = true)
    public List<MoodShareResponse> activeSharesFor(UUID patientUserId) {

        List<MoodShareResponse> shares = new ArrayList<>();

        for (MoodShareGrant grant : moodShareGrantRepository
                .findByPatientUserIdAndRevokedAtIsNull(patientUserId)) {

            shares.add(new MoodShareResponse(
                    grant.getPsychiatristProfileId(),
                    practitionerNameFor(grant.getPsychiatristProfileId()),
                    grant.getGrantedAt()));
        }
        return shares;
    }

    /**
     * Starts sharing mood history with one practitioner.
     *
     * <p>Granting again when a live grant already exists returns the existing
     * one instead of erroring. The user's intent is "this person should be able
     * to see my moods", and that is already true, so telling them it failed
     * would be confusing and untrue.
     */
    @Transactional
    public MoodShareResponse shareWith(UUID patientUserId, UUID psychiatristProfileId) {

        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findById(psychiatristProfileId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that practitioner."));

        // Sharing health data with an unverified applicant would defeat the
        // point of verifying them at all.
        if (!practitioner.isApproved()) {
            throw new ForbiddenException(
                    "You can only share your mood history with a verified practitioner.");
        }

        Optional<MoodShareGrant> existing = moodShareGrantRepository
                .findByPatientUserIdAndPsychiatristProfileIdAndRevokedAtIsNull(
                        patientUserId, psychiatristProfileId);

        if (existing.isPresent()) {
            return new MoodShareResponse(
                    psychiatristProfileId,
                    practitionerNameFor(psychiatristProfileId),
                    existing.get().getGrantedAt());
        }

        MoodShareGrant grant = new MoodShareGrant();
        grant.setPatientUserId(patientUserId);
        grant.setPsychiatristProfileId(psychiatristProfileId);
        moodShareGrantRepository.save(grant);

        auditLogWriter.record(patientUserId, AuditActions.MOOD_SHARE_GRANTED,
                "PSYCHIATRIST_PROFILE", psychiatristProfileId,
                "Patient granted mood history access", Map.of(), null);

        return new MoodShareResponse(
                psychiatristProfileId,
                practitionerNameFor(psychiatristProfileId),
                grant.getGrantedAt());
    }

    /**
     * Stops sharing.
     *
     * <p>Sets {@code revokedAt} rather than deleting the row, so the history of
     * who could see what, and when, survives. Revoking when nothing is shared
     * succeeds quietly - the end state the user asked for is already true.
     */
    @Transactional
    public void stopSharingWith(UUID patientUserId, UUID psychiatristProfileId) {

        Optional<MoodShareGrant> grant = moodShareGrantRepository
                .findByPatientUserIdAndPsychiatristProfileIdAndRevokedAtIsNull(
                        patientUserId, psychiatristProfileId);

        if (grant.isEmpty()) {
            return;
        }

        grant.get().setRevokedAt(Instant.now());
        moodShareGrantRepository.save(grant.get());

        auditLogWriter.record(patientUserId, AuditActions.MOOD_SHARE_REVOKED,
                "PSYCHIATRIST_PROFILE", psychiatristProfileId,
                "Patient withdrew mood history access", Map.of(), null);
    }

    // -----------------------------------------------------------------------
    // A practitioner reading a patient's week
    // -----------------------------------------------------------------------

    /**
     * A shared patient's week, as seen by their practitioner.
     *
     * <p>Three things happen here in a deliberate order: we confirm the caller
     * really is an approved practitioner, we confirm the patient has granted
     * access <b>and has not withdrawn it</b>, and only then do we read. The
     * read is then recorded in the audit log, so a patient can be told exactly
     * when their practitioner looked at their history.
     *
     * <p>The week is built in the <b>patient's</b> timezone, not the
     * practitioner's. The graph has to show the patient's days as the patient
     * lived them; a practitioner in Berlin reading a patient in Kolkata must
     * not see everything shifted by half a day.
     */
    @Transactional
    public WeeklyMoodResponse patientWeekFor(UUID practitionerUserId,
                                             UUID patientUserId,
                                             LocalDate anyDateInWeek) {

        PsychiatristProfile practitioner = psychiatristProfileRepository
                .findByUserId(practitionerUserId)
                .orElseThrow(() -> new ForbiddenException(
                        "Only a verified practitioner can view shared mood history."));

        if (!practitioner.isApproved()) {
            throw new ForbiddenException(
                    "Your practitioner account is still being verified.");
        }

        boolean shared = moodShareGrantRepository
                .findByPatientUserIdAndPsychiatristProfileIdAndRevokedAtIsNull(
                        patientUserId, practitioner.getId())
                .isPresent();

        if (!shared) {
            // 403 and not an empty week. An empty week would read as "this
            // patient hasn't been logging", which is a clinically misleading
            // thing to show someone.
            throw new ForbiddenException(
                    "This patient hasn't shared their mood history with you.");
        }

        User patient = userRepository.findById(patientUserId)
                .orElseThrow(() -> new NotFoundException("Patient not found."));

        LocalDate patientToday = userClock.today(patient.getTimezone());
        LocalDate referenceDate = anyDateInWeek == null ? patientToday : anyDateInWeek;
        LocalDate weekStart = userClock.startOfWeek(referenceDate);
        LocalDate weekEnd = userClock.endOfWeek(referenceDate);

        List<MoodEntry> entries = moodEntryRepository
                .findByUserIdAndEntryDateBetweenOrderByEntryDateAsc(patientUserId, weekStart, weekEnd);

        auditLogWriter.record(practitionerUserId, AuditActions.MOOD_SHARED_HISTORY_VIEWED,
                "USER", patientUserId,
                "Practitioner viewed shared mood history",
                Map.of("weekStart", weekStart.toString()), null);

        return buildWeek(weekStart, weekEnd, entries, patientToday);
    }

    // -----------------------------------------------------------------------
    // Small shared helpers
    // -----------------------------------------------------------------------

    /**
     * The calling user's local date.
     *
     * <p>Loads the user to read their timezone. That is one extra query per
     * check-in, and it is worth it: the alternative is trusting the timezone in
     * the access token, which can be up to fifteen minutes stale and would be
     * wrong for exactly the user who has just corrected it.
     */
    private LocalDate todayFor(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
        return userClock.today(user.getTimezone());
    }

    private String practitionerNameFor(UUID psychiatristProfileId) {
        return psychiatristProfileRepository.findById(psychiatristProfileId)
                .flatMap(profile -> userRepository.findById(profile.getUserId()))
                .map(User::getDisplayName)
                .orElse("Unknown practitioner");
    }

    private MoodEntryResponse toResponse(MoodEntry entry) {
        return new MoodEntryResponse(
                entry.getId(),
                entry.getEntryDate(),
                entry.getMoodScore(),
                MoodScale.labelFor(entry.getMoodScore()),
                entry.getNote(),
                entry.getCreatedAt(),
                entry.getUpdatedAt());
    }

    /**
     * Treats a note of only spaces as no note.
     *
     * <p>Without this, the UI has to decide whether "   " counts as a note when
     * choosing whether to show the note area, and different screens will
     * decide differently.
     */
    private String blankToNull(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        return note.trim();
    }

    /** Averages are shown as one decimal place; 3.7 rather than 3.6666666. */
    private double roundToOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
