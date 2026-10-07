package com.mindspace.billing;

/**
 * The webhook's signature was missing or did not verify.
 *
 * <p>This exists as its own type instead of reusing {@code IllegalArgumentException}
 * because of what the controller does with it: this is the one webhook failure
 * that answers <b>400</b> and tells the provider not to retry. Everything else
 * answers 200 or 503.
 *
 * <p>Leaning on a general-purpose exception for a decision that important went
 * wrong once already here. {@code IllegalStateException} was being thrown from
 * six different places in this package for six different reasons, and the
 * controller was mapping it to "payments are not configured, return 503". A
 * named exception per outcome means the mapping cannot drift.
 */
public class WebhookSignatureException extends RuntimeException {

    public WebhookSignatureException(String message) {
        super(message);
    }

    public WebhookSignatureException(String message, Throwable cause) {
        super(message, cause);
    }
}
