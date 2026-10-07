package com.mindspace.chat;

import com.mindspace.common.audit.AuditActions;
import com.mindspace.common.audit.AuditLogWriter;
import com.mindspace.common.safety.CrisisLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Writes safety events in their own transaction, so they cannot be rolled back.
 *
 * <h2>Why this is a separate class</h2>
 *
 * <p>This is the third place in this codebase where a security or safety
 * control had to be moved out of the caller's transaction. The pattern is worth
 * naming, because it is easy to get wrong and impossible to notice: <b>anything
 * that must survive a failure cannot share a transaction with the thing that
 * might fail.</b>
 *
 * <p>The concrete danger here. Sending a chatbot message does several things in
 * one transaction, and one of them - the call to the AI provider - talks to a
 * third party over the network and can fail. If the safety event were written
 * in that same transaction, then this would happen:
 *
 * <ol>
 *   <li>Someone writes "I want to kill myself" to the chatbot.</li>
 *   <li>The crisis check fires and a safety event is written.</li>
 *   <li>The AI provider times out, so the request fails with a 503.</li>
 *   <li>Spring rolls the transaction back, and the safety event disappears.</li>
 * </ol>
 *
 * <p>The user sees an error, tries again later or gives up, and <b>nobody is
 * ever told</b>. The worst possible moment to lose a record is exactly the
 * moment something else is going wrong.
 *
 * <p>{@code Propagation.REQUIRES_NEW} gives this method its own transaction,
 * which commits immediately. The caller can then fail freely.
 *
 * @see com.mindspace.auth.SessionRevoker
 * @see com.mindspace.auth.LoginAttemptService
 */
@Service
public class SafetyEventRecorder {

    private static final Logger log = LoggerFactory.getLogger(SafetyEventRecorder.class);

    /** What the platform did, recorded on every event so none is left ambiguous. */
    private static final String ACTION_CRISIS_RESOURCES_SHOWN = "CRISIS_RESOURCES_SHOWN";
    private static final String ACTION_SUPPORT_BANNER_SHOWN = "SUPPORT_BANNER_SHOWN";

    private final SafetyEventRepository safetyEventRepository;
    private final AuditLogWriter auditLogWriter;

    public SafetyEventRecorder(SafetyEventRepository safetyEventRepository,
                               AuditLogWriter auditLogWriter) {
        this.safetyEventRepository = safetyEventRepository;
        this.auditLogWriter = auditLogWriter;
    }

    /**
     * Records that something a user wrote suggested they may be in crisis.
     *
     * <p>Deliberately takes no text. See {@link SafetyEvent} for why the words
     * themselves are never copied into this table.
     *
     * @param userId who wrote it
     * @param source CHATBOT, POST, COMMENT, MOOD_ENTRY or MOOD_TREND
     * @param level  how serious the crisis check thought it was
     * @return the saved event, mostly so callers can log its id
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SafetyEvent record(UUID userId, String source, CrisisLevel level) {

        SafetyEvent event = new SafetyEvent();
        event.setUserId(userId);
        event.setSource(source);
        event.setSeverity(severityFor(level));
        event.setActionTaken(level == CrisisLevel.URGENT
                ? ACTION_CRISIS_RESOURCES_SHOWN
                : ACTION_SUPPORT_BANNER_SHOWN);

        SafetyEvent saved = safetyEventRepository.saveAndFlush(event);

        auditLogWriter.record(userId, AuditActions.SAFETY_EVENT_RAISED, "SAFETY_EVENT", saved.getId(),
                "Automated crisis check raised a safety event.",
                Map.of("source", source, "severity", saved.getSeverity()), null);

        // WARN, not INFO. An urgent safety event is one of the few things in
        // this application that should page a human, and log level is how the
        // alerting rules find it.
        if (level == CrisisLevel.URGENT) {
            log.warn("URGENT safety event {} raised for user {} from {}", saved.getId(), userId, source);
        } else {
            log.info("Safety event {} raised for user {} from {}", saved.getId(), userId, source);
        }

        return saved;
    }

    /**
     * Translates the detector's level into the queue's severity.
     *
     * <p>Two vocabularies exist because they answer different questions.
     * {@link CrisisLevel} is about the text ("how alarming is this language?");
     * the severity column is about the queue ("how urgently should a human look
     * at this?"). Mapping them in one visible place is better than making the
     * detector know about queue priorities.
     *
     * <p>Note that LOW is never produced. The detector returning NONE means no
     * event is written at all, so the quietest thing that reaches this table is
     * still worth someone's attention. LOW stays in the schema for events from
     * future sources that are genuinely low signal.
     */
    private String severityFor(CrisisLevel level) {
        return switch (level) {
            case URGENT -> "HIGH";
            case ELEVATED -> "MEDIUM";
            case NONE -> "LOW";
        };
    }
}
