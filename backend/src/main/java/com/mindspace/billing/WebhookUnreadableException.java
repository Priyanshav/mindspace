package com.mindspace.billing;

/**
 * The signature verified, but the body could not be read as an event.
 *
 * <p>Separate from {@link WebhookSignatureException} because it means the
 * opposite thing. The signature passing proves the provider really sent this,
 * so it is not an attack and must not be answered with 400 - the fault is on
 * our side, most likely an SDK version that predates a new event shape.
 *
 * <p>The controller answers 200 and logs at ERROR: retrying would fail in
 * exactly the same way, and a human needs to look at it.
 */
public class WebhookUnreadableException extends RuntimeException {

    public WebhookUnreadableException(String message, Throwable cause) {
        super(message, cause);
    }
}
