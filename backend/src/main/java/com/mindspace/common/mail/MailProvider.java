package com.mindspace.common.mail;

/**
 * Sending transactional email, behind an interface.
 *
 * <p>Same pattern as the AI and billing providers: the business logic asks for
 * "send this person a verification link" and does not know or care whether
 * that goes through Resend, Amazon SES, or a log line in development. Swapping
 * provider is a configuration change, not a code change.
 */
public interface MailProvider {

    void sendEmailVerification(String toEmail, String displayName, String verificationLink);

    void sendPasswordReset(String toEmail, String displayName, String resetLink);

    void sendGenericNotification(String toEmail, String subject, String body);
}
