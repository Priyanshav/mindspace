package com.mindspace.appointments;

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
import java.time.LocalTime;
import java.util.UUID;

/**
 * "I work Mondays, 9am to 5pm, in 50 minute slots."
 *
 * <p><b>Why a repeating rule instead of a list of slots.</b> Storing every
 * bookable slot as a row would mean generating them forever into the future,
 * and rewriting thousands of rows whenever a practitioner changed their hours.
 * A handful of rules describes the same thing and can be projected onto any
 * date range on demand.
 *
 * <p><b>Why start and end are {@link LocalTime} with a separate timezone.</b>
 * "I work from 9" means nine on the practitioner's clock, and it keeps meaning
 * nine when the clocks change. Storing it as an instant would silently shift
 * their working day by an hour twice a year.
 *
 * <p>{@code dayOfWeek} is 0 for Monday through 6 for Sunday, matching the
 * Monday-first weeks used everywhere else in the product.
 */
@Entity
@Table(name = "availability_rules")
@Getter
@Setter
@NoArgsConstructor
public class AvailabilityRule {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID psychiatristProfileId;

    /** 0 = Monday ... 6 = Sunday. */
    @Column(nullable = false)
    private short dayOfWeek;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    @Column(nullable = false)
    private short slotMinutes = 50;

    /** The practitioner's timezone, in which startTime and endTime are read. */
    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(nullable = false)
    private LocalDate effectiveFrom = LocalDate.now();

    /** Null means "still in force". */
    private LocalDate effectiveTo;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
