package com.mindspace.exercises;

import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.common.time.UserClock;
import com.mindspace.exercises.dto.CompleteExerciseRequest;
import com.mindspace.exercises.dto.ExerciseCompletionResponse;
import com.mindspace.exercises.dto.ExerciseResponse;
import com.mindspace.exercises.dto.StreakResponse;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The exercise library, completions, and the exercise streak.
 *
 * <h2>How the streak works, and why it is generous</h2>
 *
 * <p>A day counts if the user completed any exercise on it, in their own
 * timezone. The streak survives today not having happened yet: if they did
 * something yesterday and nothing so far today, the streak stands and is
 * marked "at risk". It only breaks once a whole day has passed with nothing.
 *
 * <p>That choice is deliberate. A streak that resets at midnight punishes
 * someone for doing their breathing exercise in the evening rather than the
 * morning. The feature exists to encourage a habit; a punitive version of it
 * would make people who are already struggling feel worse, which is the
 * opposite of the point.
 */
@Service
public class ExerciseService {

    /** The streak type name stored in {@code user_streaks.streak_type}. */
    private static final String EXERCISE_STREAK = "EXERCISE";

    /** How far back to rebuild a streak from raw completions, in days. */
    private static final int STREAK_REBUILD_DAYS = 400;

    private final ExerciseRepository exerciseRepository;
    private final ExerciseCompletionRepository completionRepository;
    private final UserStreakRepository userStreakRepository;
    private final UserRepository userRepository;
    private final UserClock userClock;

    public ExerciseService(ExerciseRepository exerciseRepository,
                           ExerciseCompletionRepository completionRepository,
                           UserStreakRepository userStreakRepository,
                           UserRepository userRepository,
                           UserClock userClock) {
        this.exerciseRepository = exerciseRepository;
        this.completionRepository = completionRepository;
        this.userStreakRepository = userStreakRepository;
        this.userRepository = userRepository;
        this.userClock = userClock;
    }

    // -----------------------------------------------------------------------
    // Browsing
    // -----------------------------------------------------------------------

    /**
     * The exercise library.
     *
     * @param kind         filter by kind, or null for everything
     * @param viewerUserId null for a guest
     */
    @Transactional(readOnly = true)
    public List<ExerciseResponse> library(String kind, UUID viewerUserId) {

        List<Exercise> exercises = exerciseRepository.findLive(blankToNull(kind));

        Set<UUID> completedByViewer = viewerUserId == null
                ? Set.of()
                : completedExerciseIdsFor(viewerUserId);

        List<ExerciseResponse> responses = new ArrayList<>();
        for (Exercise exercise : exercises) {
            responses.add(toResponse(exercise, completedByViewer));
        }
        return responses;
    }

    /** One exercise by its readable slug. */
    @Transactional(readOnly = true)
    public ExerciseResponse bySlug(String slug, UUID viewerUserId) {

        Exercise exercise = exerciseRepository.findBySlug(slug)
                .orElseThrow(() -> new NotFoundException("We couldn't find that exercise."));

        // An unpublished exercise is visible to whoever wrote it, so a
        // practitioner can check their submission while it waits for review.
        boolean isAuthor = viewerUserId != null
                && viewerUserId.equals(exercise.getCreatedByUserId());

        if (!exercise.isLive() && !isAuthor) {
            throw new NotFoundException("We couldn't find that exercise.");
        }

        Set<UUID> completed = viewerUserId == null
                ? Set.of()
                : completedExerciseIdsFor(viewerUserId);

        return toResponse(exercise, completed);
    }

    // -----------------------------------------------------------------------
    // Completing an exercise
    // -----------------------------------------------------------------------

    /**
     * Records a completion and updates the streak.
     *
     * <p>No check for "already done today". Repeating an exercise is
     * encouraged, and each completion is a real event.
     */
    @Transactional
    public StreakResponse complete(UUID userId, UUID exerciseId, CompleteExerciseRequest request) {

        Exercise exercise = exerciseRepository.findById(exerciseId)
                .orElseThrow(() -> new NotFoundException("We couldn't find that exercise."));

        if (!exercise.isLive()) {
            throw new ForbiddenException("That exercise isn't available.");
        }

        ExerciseCompletion completion = new ExerciseCompletion();
        completion.setUserId(userId);
        completion.setExerciseId(exerciseId);
        completion.setDurationSeconds(request == null ? null : request.durationSeconds());
        completion.setPrivateNote(request == null ? null : blankToNull(request.privateNote()));
        completionRepository.save(completion);

        return recordActivityDay(userId);
    }

    /**
     * Moves the streak on by one day, if today has not been counted yet.
     *
     * <p>Three cases, written out rather than combined into arithmetic:
     * today already counted (nothing to do), yesterday counted (continue), and
     * anything else (start again at one).
     */
    private StreakResponse recordActivityDay(UUID userId) {

        LocalDate today = todayFor(userId);

        UserStreak streak = userStreakRepository.findFor(userId, EXERCISE_STREAK)
                .orElseGet(() -> new UserStreak(userId, EXERCISE_STREAK));

        LocalDate lastDay = streak.getLastActivityDate();

        if (today.equals(lastDay)) {
            // Already counted today. Doing a second exercise does not extend
            // the streak - the streak counts days, not sessions.
            return toStreakResponse(streak, today);
        }

        if (lastDay != null && today.minusDays(1).equals(lastDay)) {
            streak.setCurrentCount(streak.getCurrentCount() + 1);
        } else {
            streak.setCurrentCount(1);
        }

        if (streak.getCurrentCount() > streak.getLongestCount()) {
            streak.setLongestCount(streak.getCurrentCount());
        }

        streak.setLastActivityDate(today);
        streak.setUpdatedAt(Instant.now());
        userStreakRepository.save(streak);

        return toStreakResponse(streak, today);
    }

    // -----------------------------------------------------------------------
    // Reading the streak
    // -----------------------------------------------------------------------

    /**
     * The user's exercise streak.
     *
     * <p>Reads the stored counter, but first checks whether it has gone stale.
     * A stored streak of 12 whose last activity was a fortnight ago is not a
     * streak of 12; it is a streak of 0 that nobody has updated since it broke.
     * Nothing runs at midnight to notice that, so we notice on read.
     */
    @Transactional
    public StreakResponse streakFor(UUID userId) {

        LocalDate today = todayFor(userId);

        Optional<UserStreak> stored = userStreakRepository.findFor(userId, EXERCISE_STREAK);
        if (stored.isEmpty()) {
            return new StreakResponse(EXERCISE_STREAK, 0, 0, null, false, false);
        }

        UserStreak streak = stored.get();
        LocalDate lastDay = streak.getLastActivityDate();

        boolean broken = lastDay == null || lastDay.isBefore(today.minusDays(1));

        if (broken && streak.getCurrentCount() != 0) {
            // Zero it and persist, so the next read is not doing this again and
            // so the number the user sees matches what is stored.
            streak.setCurrentCount(0);
            streak.setUpdatedAt(Instant.now());
            userStreakRepository.save(streak);
        }

        return toStreakResponse(streak, today);
    }

    /**
     * Rebuilds the stored streak from the raw completions.
     *
     * <p>Not called on the normal path. It exists because a stored counter can
     * drift - a failed transaction, a restored backup, a bug - and when that
     * happens there needs to be a way to recompute the truth rather than argue
     * with a user about their own history. Exposed to administrators only.
     */
    @Transactional
    public StreakResponse rebuildStreak(UUID userId) {

        User user = loadUser(userId);
        LocalDate today = userClock.today(user.getTimezone());

        Instant since = Instant.now().minus(STREAK_REBUILD_DAYS, ChronoUnit.DAYS);
        List<java.sql.Date> activityDays = completionRepository.findActivityDays(
                userId, user.getTimezone(), since);

        List<LocalDate> days = new ArrayList<>();
        for (java.sql.Date day : activityDays) {
            days.add(day.toLocalDate());
        }

        int current = countCurrentRun(days, today);
        int longest = countLongestRun(days);

        UserStreak streak = userStreakRepository.findFor(userId, EXERCISE_STREAK)
                .orElseGet(() -> new UserStreak(userId, EXERCISE_STREAK));

        streak.setCurrentCount(current);
        // longest can never be less than current, or the CHECK constraint in
        // the schema will refuse the row - which is exactly what we want it to
        // do if this calculation is ever wrong.
        streak.setLongestCount(Math.max(longest, current));
        streak.setLastActivityDate(days.isEmpty() ? null : days.get(0));
        streak.setUpdatedAt(Instant.now());
        userStreakRepository.save(streak);

        return toStreakResponse(streak, today);
    }

    /** Consecutive days counting back from today or yesterday. */
    private int countCurrentRun(List<LocalDate> sortedNewestFirst, LocalDate today) {

        if (sortedNewestFirst.isEmpty()) {
            return 0;
        }
        LocalDate mostRecent = sortedNewestFirst.get(0);
        if (mostRecent.isBefore(today.minusDays(1))) {
            return 0;
        }

        int run = 1;
        LocalDate expected = mostRecent.minusDays(1);
        for (int index = 1; index < sortedNewestFirst.size(); index++) {
            if (sortedNewestFirst.get(index).equals(expected)) {
                run++;
                expected = expected.minusDays(1);
            } else {
                break;
            }
        }
        return run;
    }

    /** The longest run anywhere in the history. */
    private int countLongestRun(List<LocalDate> sortedNewestFirst) {

        if (sortedNewestFirst.isEmpty()) {
            return 0;
        }
        int longest = 1;
        int run = 1;
        for (int index = 1; index < sortedNewestFirst.size(); index++) {
            if (sortedNewestFirst.get(index).equals(sortedNewestFirst.get(index - 1).minusDays(1))) {
                run++;
                longest = Math.max(longest, run);
            } else {
                run = 1;
            }
        }
        return longest;
    }

    // -----------------------------------------------------------------------
    // History
    // -----------------------------------------------------------------------

    /** The user's recent completions, most recent first. */
    @Transactional(readOnly = true)
    public List<ExerciseCompletionResponse> historyFor(UUID userId, int limit) {

        List<ExerciseCompletionResponse> history = new ArrayList<>();

        for (ExerciseCompletion completion : completionRepository
                .findByUserIdOrderByCompletedAtDesc(userId, PageRequest.of(0, Math.min(limit, 100)))) {

            // The exercise may have been retired since. The completion is kept
            // either way - a streak someone earned should not vanish because we
            // withdrew a breathing exercise.
            String title = exerciseRepository.findById(completion.getExerciseId())
                    .map(Exercise::getTitle)
                    .orElse("Removed exercise");

            history.add(new ExerciseCompletionResponse(
                    completion.getExerciseId(),
                    title,
                    completion.getCompletedAt(),
                    completion.getDurationSeconds(),
                    completion.getPrivateNote()));
        }
        return history;
    }

    // -----------------------------------------------------------------------
    // Shared helpers
    // -----------------------------------------------------------------------

    private Set<UUID> completedExerciseIdsFor(UUID userId) {
        Set<UUID> ids = new HashSet<>();
        for (ExerciseCompletion completion : completionRepository
                .findByUserIdOrderByCompletedAtDesc(userId, PageRequest.of(0, 500))) {
            ids.add(completion.getExerciseId());
        }
        return ids;
    }

    private ExerciseResponse toResponse(Exercise exercise, Set<UUID> completedByViewer) {

        String authorName = null;
        if (exercise.getCreatedByUserId() != null) {
            authorName = userRepository.findById(exercise.getCreatedByUserId())
                    .map(User::getDisplayName)
                    .orElse(null);
        }

        return new ExerciseResponse(
                exercise.getId(),
                exercise.getSlug(),
                exercise.getTitle(),
                exercise.getKind(),
                exercise.getSummary(),
                exercise.getBodyMarkdown(),
                exercise.getDurationMinutes(),
                exercise.getDifficulty(),
                exercise.getSource(),
                authorName,
                exercise.getMediaAssetId(),
                completionRepository.countByExerciseId(exercise.getId()),
                completedByViewer.contains(exercise.getId()));
    }

    private StreakResponse toStreakResponse(UserStreak streak, LocalDate today) {

        LocalDate lastDay = streak.getLastActivityDate();
        boolean activeToday = today.equals(lastDay);
        boolean atRisk = !activeToday
                && lastDay != null
                && lastDay.equals(today.minusDays(1))
                && streak.getCurrentCount() > 0;

        return new StreakResponse(
                streak.getId().getStreakType(),
                streak.getCurrentCount(),
                streak.getLongestCount(),
                lastDay,
                activeToday,
                atRisk);
    }

    private LocalDate todayFor(UUID userId) {
        return userClock.today(loadUser(userId).getTimezone());
    }

    private User loadUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
    }

    private String blankToNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.trim();
    }
}
