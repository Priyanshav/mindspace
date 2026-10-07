package com.mindspace.exercises;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExerciseRepository extends JpaRepository<Exercise, UUID> {

    /**
     * A note on the {@code :kind IS NULL OR} shape used below.
     *
     * <p>It works here only because {@code :kind} is a string. Postgres falls
     * back to {@code text} for a parameter it cannot type, which is compatible
     * with the column, so the null case runs fine.
     *
     * <p>It does <b>not</b> work for a timestamp. The same shape in
     * {@code ChatMessageRepository} produced
     * {@code ERROR: could not determine data type of parameter $2} and a 500 on
     * every chatbot message. Do not copy this pattern for a date, an instant or
     * a uuid without testing the null case - see
     * {@link com.mindspace.chat.ChatMessageRepository#findVisible} for what to
     * do instead.
     */


    Optional<Exercise> findBySlug(String slug);

    /**
     * Everything live, newest first, optionally filtered by kind.
     *
     * <p>The null check on {@code :kind} inside the query means one method
     * serves both "all exercises" and "just breathing exercises". Two methods
     * would drift apart the moment the live-content rule changed, and this rule
     * is one that must not differ between screens.
     */
    @Query("""
           SELECT e FROM Exercise e
            WHERE e.moderationStatus = 'APPROVED'
              AND e.publishedAt IS NOT NULL
              AND (:kind IS NULL OR e.kind = :kind)
            ORDER BY e.publishedAt DESC
           """)
    List<Exercise> findLive(@Param("kind") String kind);

    /** The review queue for practitioner-contributed exercises. */
    List<Exercise> findByModerationStatusOrderByCreatedAtAsc(String moderationStatus);

    List<Exercise> findByCreatedByUserIdOrderByCreatedAtDesc(UUID createdByUserId);
}
