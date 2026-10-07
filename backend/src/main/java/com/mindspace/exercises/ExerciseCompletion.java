package com.mindspace.exercises;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A record that somebody finished an exercise.
 *
 * <p>Unlike a mood entry, there is deliberately <b>no</b> once-per-day
 * constraint. Doing a breathing exercise four times in a bad afternoon is
 * exactly the behaviour this product wants to support, and each of those is a
 * real event worth recording.
 *
 * <p>{@code privateNote} is private in the strong sense: never shown to anyone
 * else, never included in a share, and not readable by administrators.
 */
@Entity
@Table(name = "exercise_completions")
@Getter
@Setter
@NoArgsConstructor
public class ExerciseCompletion {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private UUID exerciseId;

    @Column(nullable = false, updatable = false)
    private Instant completedAt = Instant.now();

    /** How long they actually spent, if the client measured it. */
    private Integer durationSeconds;

    @Column(length = 1000)
    private String privateNote;
}
