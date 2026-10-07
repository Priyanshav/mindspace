package com.mindspace.common.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * The one way to write an audit log entry.
 *
 * <p>Note {@code Propagation.REQUIRES_NEW}. The audit entry is written in its
 * own transaction, so that if the action being audited later fails and rolls
 * back, the record of the attempt still survives. An attempted role change that
 * errored out is exactly the kind of thing you want to see afterwards.
 *
 * <p>Equally, a failure to write the audit row must never break the user's
 * request, so the write is flushed inside a try/catch and logged rather than
 * rethrown. A missing audit line is bad; a user unable to sign up because of a
 * missing audit line is worse.
 */
@Service
public class AuditLogWriter {

    private static final Logger log = LoggerFactory.getLogger(AuditLogWriter.class);

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditLogWriter(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID actorUserId,
                       String action,
                       String targetType,
                       UUID targetId,
                       String reason,
                       Map<String, Object> metadata,
                       String ipAddress) {
        try {
            AuditLog entry = new AuditLog();
            entry.setActorUserId(actorUserId);
            entry.setAction(action);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId);
            entry.setReason(reason);
            entry.setMetadata(metadata == null || metadata.isEmpty()
                    ? "{}"
                    : objectMapper.writeValueAsString(metadata));
            entry.setIpAddress(ipAddress);

            // saveAndFlush, not save.
            //
            // save() only queues the INSERT; Hibernate sends it when the
            // transaction commits, which happens AFTER this method returns -
            // and therefore after the catch block below has gone out of scope.
            // With plain save(), a database error here would escape and fail
            // the caller's request, which is the exact opposite of what this
            // try/catch is for. Flushing inside the try makes the failure
            // happen where we can actually contain it.
            auditLogRepository.saveAndFlush(entry);
        } catch (Exception ex) {
            log.error("Failed to write audit log entry action={} targetType={} targetId={}",
                    action, targetType, targetId, ex);
        }
    }

    /** Convenience overload for the common case with no extra metadata. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID actorUserId, String action, String targetType, UUID targetId) {
        record(actorUserId, action, targetType, targetId, null, Map.of(), null);
    }
}
