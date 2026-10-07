package com.mindspace.auth;

import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Revokes every sign-in session for one user when a token looks stolen.
 *
 * <h2>Why this is a separate class</h2>
 *
 * <p>Same trap as {@link LoginAttemptService}, and this one was worse.
 *
 * <p>Reuse detection used to revoke the sessions and then throw, both inside
 * {@code AuthService.refresh}'s transaction. Spring rolled the transaction back
 * on the way out, so the revocation was undone. The audit log still recorded
 * "all sessions revoked" - because {@link AuditLogWriter} already runs in its
 * own transaction - while the stolen token kept working. A security control
 * that logs success and does nothing is worse than no control at all, since
 * nobody goes looking for it.
 *
 * <p>{@code Propagation.REQUIRES_NEW} means the revocation commits before the
 * caller throws, so it cannot be undone.
 */
@Service
public class SessionRevoker {

    private static final Logger log = LoggerFactory.getLogger(SessionRevoker.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditLogWriter auditLogWriter;

    public SessionRevoker(RefreshTokenRepository refreshTokenRepository,
                          AuditLogWriter auditLogWriter) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogWriter = auditLogWriter;
    }

    /**
     * Signs the user out of everything after a revoked refresh token was
     * presented a second time.
     *
     * <p>A refresh token is single use. Presenting one that was already used
     * means two parties hold the same token, so one of them copied it. We have
     * no way to tell the real user from the thief, so we end every session and
     * make both sign in again. The real user is mildly inconvenienced; the
     * thief is locked out.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllSessionsAfterSuspectedTheft(UUID userId, String ipAddress) {

        int revokedCount = refreshTokenRepository.revokeAllForUser(userId, Instant.now());

        auditLogWriter.record(userId, AuditActions.REFRESH_TOKEN_REUSE_DETECTED, "USER", userId,
                "A revoked refresh token was presented again; all sessions revoked.",
                Map.of("sessionsRevoked", revokedCount), ipAddress);

        // Logged at WARN because this is one of the few events worth an alert.
        // It means either a stolen token or a client bug retrying old tokens,
        // and both are worth a human looking at them.
        log.warn("Refresh token reuse detected for user {}; revoked {} session(s)",
                userId, revokedCount);
    }
}
