package com.mindspace.chat;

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
 * How many times a user has done something in one period.
 *
 * <p>Used for plan limits, such as the Free plan's daily chatbot allowance.
 *
 * <p><b>The period is part of the primary key.</b> That is what makes the
 * counter reset without anything having to run at midnight: a new day is a new
 * row that starts at zero, and yesterday's row simply stops being looked at.
 * A single mutable counter would need a scheduled job to reset it, and a
 * scheduled job that does not run is a limit that never resets.
 */
@Entity
@Table(name = "usage_counters")
@Getter
@Setter
@NoArgsConstructor
public class UsageCounter {

    @EmbeddedId
    private UsageCounterId id;

    @Column(nullable = false)
    private int count = 0;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public UsageCounter(UUID userId, String counterKey, LocalDate periodStart) {
        this.id = new UsageCounterId(userId, counterKey, periodStart);
    }

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class UsageCounterId implements Serializable {

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        /** For example "chatbot.messages.daily". */
        @Column(name = "counter_key", nullable = false, length = 50)
        private String counterKey;

        /** The user's local date the period began. */
        @Column(name = "period_start", nullable = false)
        private LocalDate periodStart;
    }
}
