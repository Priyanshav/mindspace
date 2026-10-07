package com.mindspace.exercises;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ExerciseCompletionRepository extends JpaRepository<ExerciseCompletion, UUID> {

    List<ExerciseCompletion> findByUserIdOrderByCompletedAtDesc(UUID userId, Pageable pageable);

    long countByUserId(UUID userId);

    long countByExerciseId(UUID exerciseId);

    /**
     * The distinct days a user did any exercise, newest first.
     *
     * <p>Distinct days, not completions, because the streak counts days of
     * activity. Four sessions on Tuesday is one day of the streak, not four.
     *
     * <p>Returns strings rather than dates because the cast has to happen in
     * SQL: the day depends on the user's timezone, which is passed in.
     */
    @Query(value = """
           SELECT DISTINCT (completed_at AT TIME ZONE :userTimezone)::date AS activity_day
             FROM exercise_completions
            WHERE user_id = :userId
              AND completed_at >= :since
            ORDER BY activity_day DESC
           """, nativeQuery = true)
    List<java.sql.Date> findActivityDays(@Param("userId") UUID userId,
                                          @Param("userTimezone") String userTimezone,
                                          @Param("since") Instant since);
}
