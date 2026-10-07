package com.mindspace.exercises;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A stored streak count.
 *
 * <p><b>Why this exists when mood streaks are computed instead.</b> A mood
 * streak can be counted from {@code mood_entries}, because one entry per day
 * <i>is</i> the streak. Exercises have many completions per day and none on
 * others, so counting days of activity means a distinct-date query over a
 * growing table on every page load. Storing the count trades a little
 * duplication for a lookup that stays fast.
 *
 * <p>{@code CHECK (longest_count >= current_count)} in the schema catches the
 * obvious bug where the current streak is updated and the record is not.
 */
@Entity
@Table(name = "user_streaks")
@Getter
@Setter
@NoArgsConstructor
public class UserStreak {

    @EmbeddedId
    private UserStreakId id;

    @Column(nullable = false)
    private int currentCount = 0;

    @Column(nullable = false)
    private int longestCount = 0;

    /** The last day that counted, in the user's own timezone. */
    private LocalDate lastActivityDate;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public UserStreak(UUID userId, String streakType) {
        this.id = new UserStreakId(userId, streakType);
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class UserStreakId implements Serializable {

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        /** MOOD_LOG or EXERCISE. */
        @Column(name = "streak_type", nullable = false, length = 20)
        private String streakType;
    }
}
