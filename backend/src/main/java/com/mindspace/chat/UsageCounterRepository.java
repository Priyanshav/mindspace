package com.mindspace.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface UsageCounterRepository
        extends JpaRepository<UsageCounter, UsageCounter.UsageCounterId> {

    default Optional<UsageCounter> findFor(UUID userId, String counterKey, LocalDate periodStart) {
        return findById(new UsageCounter.UsageCounterId(userId, counterKey, periodStart));
    }

    /**
     * Adds one to a counter, creating the row if this is the first use today.
     *
     * <h2>Why this is a hand-written INSERT ... ON CONFLICT</h2>
     *
     * <p>The obvious version is: load the counter, add one, save it. That reads
     * more clearly, and it is wrong under concurrency. Two requests that load
     * the same count of 4 both save 5, so two messages have been sent and only
     * one was counted. With two browser tabs open, or a double-tapped send
     * button, that is not a theoretical race - and a limit that can be beaten
     * by clicking twice is not a limit.
     *
     * <p>It also fixes the other half of the same problem. Load-then-insert
     * means two first-ever messages both try to INSERT the same primary key and
     * one of them fails with a constraint violation, which the user sees as a
     * 500 on a perfectly ordinary action.
     *
     * <p>{@code ON CONFLICT ... DO UPDATE} makes the database do both jobs in
     * one statement: insert if absent, add one if present, with the row locked
     * for the duration. It is more SQL to read than {@code count + 1} in Java,
     * and it is the version that is actually correct.
     *
     * <p>{@code updated_at} is left to the table's trigger on the UPDATE branch
     * and set explicitly on the INSERT branch.
     */
    @Modifying
    @Query(value = """
                   INSERT INTO usage_counters (user_id, counter_key, period_start, count, updated_at)
                        VALUES (:userId, :counterKey, :periodStart, 1, now())
                   ON CONFLICT (user_id, counter_key, period_start)
                     DO UPDATE SET count = usage_counters.count + 1
                   """,
            nativeQuery = true)
    void incrementBy1(@Param("userId") UUID userId,
                      @Param("counterKey") String counterKey,
                      @Param("periodStart") LocalDate periodStart);
}
