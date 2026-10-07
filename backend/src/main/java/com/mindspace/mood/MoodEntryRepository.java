package com.mindspace.mood;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MoodEntryRepository extends JpaRepository<MoodEntry, UUID> {

    /** Used to answer "have I already logged today?". */
    Optional<MoodEntry> findByUserIdAndEntryDate(UUID userId, LocalDate entryDate);

    /**
     * Every entry in a date range, oldest first.
     *
     * <p>Ordered ascending because the caller lays these out left to right as
     * Monday through Sunday, and sorting in SQL is cheaper and less error-prone
     * than sorting in Java afterwards.
     */
    List<MoodEntry> findByUserIdAndEntryDateBetweenOrderByEntryDateAsc(
            UUID userId, LocalDate fromDate, LocalDate toDate);

    /** Most recent entries first, for the "history" list. */
    List<MoodEntry> findByUserIdOrderByEntryDateDesc(UUID userId);

    /**
     * The dates a user has logged, newest first, capped.
     *
     * <p>Returns only the dates because the streak calculation needs nothing
     * else, and pulling notes and scores for a year of entries to count
     * consecutive days would be wasteful.
     */
    @Query("SELECT m.entryDate FROM MoodEntry m WHERE m.userId = :userId ORDER BY m.entryDate DESC")
    List<LocalDate> findRecentEntryDates(@Param("userId") UUID userId,
                                         org.springframework.data.domain.Pageable pageable);

    long countByUserId(UUID userId);
}
