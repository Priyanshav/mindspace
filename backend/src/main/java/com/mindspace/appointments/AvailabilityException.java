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
 * A one-off change to the usual pattern: a day off, or extra hours.
 *
 * <p>{@code isAvailable} false with no times means the whole day is blocked -
 * the common case, a holiday. With times, it blocks or opens just that window.
 *
 * <p>Exceptions beat rules. That ordering is what makes "I'm away on the 14th"
 * work without having to edit the weekly pattern and remember to put it back.
 */
@Entity
@Table(name = "availability_exceptions")
@Getter
@Setter
@NoArgsConstructor
public class AvailabilityException {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID psychiatristProfileId;

    @Column(nullable = false)
    private LocalDate exceptionDate;

    /** Null with endTime null means the whole day. */
    private LocalTime startTime;

    private LocalTime endTime;

    /** False blocks the period; true opens it outside the usual hours. */
    @Column(nullable = false)
    private boolean isAvailable;

    @Column(length = 200)
    private String note;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** True when this exception covers the entire day. */
    public boolean coversWholeDay() {
        return startTime == null && endTime == null;
    }
}
