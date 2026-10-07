package com.mindspace.auth;

import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Counts wrong passwords and locks an account after too many in a row.
 *
 * <h2>Why this is a separate class</h2>
 *
 * <p>This looks like it belongs inside {@link AuthService#login}, and it used
 * to live there. It had to move out because of a bug worth explaining, since
 * the same trap catches people repeatedly.
 *
 * <p>A failed sign-in ends by throwing an exception. Spring rolls a transaction
 * back whenever a runtime exception escapes it. So when the counter was
 * incremented inside the sign-in transaction, the increment was rolled back on
 * the way out - every single time. The counter sat at zero forever and the
 * account never locked, while the code read as though it did. Nothing failed
 * loudly; the protection was simply absent.
 *
 * <p>The fix is {@code Propagation.REQUIRES_NEW} below. Each method here runs
 * in its own transaction that commits as soon as the method returns, before the
 * caller throws. The caller's rollback can no longer undo it.
 *
 * <p>This is the same reasoning as {@link AuditLogWriter}: a record of a failed
 * attempt has to outlive the failure it is recording.
 */
@Service
public class LoginAttemptService {

    /** How many wrong passwords in a row before the account locks. */
    private static final int MAX_FAILED_ATTEMPTS = 5;

    /**
     * How long the lock lasts. Long enough to make automated guessing
     * pointless, short enough that someone who simply mistyped their password
     * is not locked out for the rest of the day.
     */
    private static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final AuditLogWriter auditLogWriter;

    public LoginAttemptService(UserRepository userRepository, AuditLogWriter auditLogWriter) {
        this.userRepository = userRepository;
        this.auditLogWriter = auditLogWriter;
    }

    /**
     * Records one wrong password and locks the account if the limit is reached.
     *
     * <p>Takes a user id rather than a {@code User} object on purpose. This
     * method runs in its own transaction, so it needs its own freshly loaded
     * copy of the row. Reusing the caller's copy would mix entities from two
     * different transactions, which is the sort of thing that works in testing
     * and then misbehaves under load.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedAttempt(UUID userId, String ipAddress) {

        Optional<User> maybeUser = userRepository.findById(userId);
        if (maybeUser.isEmpty()) {
            return; // Deleted between the sign-in attempt and now. Nothing to count.
        }
        User user = maybeUser.get();

        user.setFailedLoginCount(user.getFailedLoginCount() + 1);

        if (user.getFailedLoginCount() >= MAX_FAILED_ATTEMPTS) {
            user.setLockedUntil(Instant.now().plus(LOCKOUT_DURATION));

            // Reset the counter as well as setting the lock. Otherwise, once
            // the lock expired the count would still be at the limit and the
            // very next mistake would re-lock the account immediately.
            user.setFailedLoginCount(0);

            auditLogWriter.record(null, AuditActions.USER_LOCKED_OUT, "USER", user.getId(),
                    "Too many failed sign-in attempts",
                    Map.of("lockedForMinutes", LOCKOUT_DURATION.toMinutes()),
                    ipAddress);
        }

        userRepository.save(user);
    }

    /**
     * Clears the counter and any expired lock after a successful sign-in.
     *
     * <p>Also runs in its own transaction, purely so that both outcomes of a
     * sign-in are handled the same way and neither depends on what the caller
     * does with its transaction afterwards.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccessfulAttempt(UUID userId) {

        Optional<User> maybeUser = userRepository.findById(userId);
        if (maybeUser.isEmpty()) {
            return;
        }
        User user = maybeUser.get();

        // Skip the write when there is nothing to clear. Most sign-ins are by
        // people who typed their password correctly the first time, and this
        // avoids an UPDATE on every one of them.
        if (user.getFailedLoginCount() == 0 && user.getLockedUntil() == null) {
            return;
        }

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userRepository.save(user);
    }
}
