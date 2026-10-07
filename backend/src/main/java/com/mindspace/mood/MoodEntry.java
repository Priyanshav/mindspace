package com.mindspace.mood;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One day's mood check-in.
 *
 * <p>{@code entryDate} is a {@link LocalDate}, not an instant, and that is the
 * most important thing about this class. The check-in is once per calendar day
 * <b>in the user's own timezone</b>, so the key has to be a plain date that the
 * application computes from {@code users.timezone}. See
 * {@link com.mindspace.common.time.UserClock}.
 *
 * <p>The note is private. It is never included in the social feed, never
 * readable by an administrator, and only visible to a practitioner the user has
 * explicitly shared with.
 */
@Entity
@Table(name = "mood_entries")
@Getter
@Setter
@NoArgsConstructor
public class MoodEntry {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    /** The user's local calendar date. Never changes once written. */
    @Column(nullable = false, updatable = false)
    private LocalDate entryDate;

    /** 1 = Very Sad, 2 = Sad, 3 = Neutral, 4 = Good, 5 = Great. */
    @Column(nullable = false)
    private short moodScore;

    /** Optional free text, capped at 500 characters by the database. */
    @Column(length = 500)
    private String note;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();
}
