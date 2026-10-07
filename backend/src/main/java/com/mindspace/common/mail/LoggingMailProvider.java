package com.mindspace.common.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * The development mail provider: it writes the email to the application log
 * instead of sending it.
 *
 * <p>This exists so the whole sign-up and password-reset flow can be tested
 * locally with no mail account, no API key and no risk of emailing a real
 * person by accident. You copy the link out of the log and paste it into the
 * browser.
 *
 * <p>Active only when {@code mindspace.mail.provider=logging}, which is the
 * default in the dev profile and is never set in production.
 */
@Service
@ConditionalOnProperty(name = "mindspace.mail.provider", havingValue = "logging", matchIfMissing = true)
public class LoggingMailProvider implements MailProvider {

    private static final Logger log = LoggerFactory.getLogger(LoggingMailProvider.class);

    @Override
    public void sendEmailVerification(String toEmail, String displayName, String verificationLink) {
        log.info("""

                ==================== EMAIL (not really sent) ====================
                To:      {}
                Subject: Confirm your email address
                Hi {}, please confirm your email by opening:
                {}
                =================================================================
                """, toEmail, displayName, verificationLink);
    }

    @Override
    public void sendPasswordReset(String toEmail, String displayName, String resetLink) {
        log.info("""

                ==================== EMAIL (not really sent) ====================
                To:      {}
                Subject: Reset your password
                Hi {}, you can set a new password here:
                {}
                =================================================================
                """, toEmail, displayName, resetLink);
    }

    @Override
    public void sendGenericNotification(String toEmail, String subject, String body) {
        log.info("""

                ==================== EMAIL (not really sent) ====================
                To:      {}
                Subject: {}
                {}
                =================================================================
                """, toEmail, subject, body);
    }
}
