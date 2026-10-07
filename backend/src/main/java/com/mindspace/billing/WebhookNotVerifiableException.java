package com.mindspace.billing;

/**
 * A webhook arrived but this instance has no way to check whether it is real.
 *
 * <p>In practice that means payments are running in mock mode - there is no
 * webhook secret configured, so there is nothing to verify an HMAC against.
 *
 * <p>The controller answers <b>503</b> to this, deliberately. Answering 200
 * would tell the provider "received and handled" about a message we could not
 * authenticate, which is a lie, and the provider would stop retrying. A 503
 * makes it keep retrying while somebody fixes the configuration, and the
 * retries are the alarm.
 *
 * <p>Note that this cannot happen in production: {@link BillingConfiguration}
 * refuses to start without a secret key and a webhook secret.
 */
public class WebhookNotVerifiableException extends RuntimeException {

    public WebhookNotVerifiableException(String message) {
        super(message);
    }
}
