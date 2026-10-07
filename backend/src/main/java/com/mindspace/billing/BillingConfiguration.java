package com.mindspace.billing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

/**
 * Chooses the payment provider, and refuses a dangerous choice in production.
 *
 * <p>Same shape as {@link com.mindspace.media.MediaStorageConfiguration}, and
 * the reason to fail loudly here is even stronger. Without the check, a missing
 * Stripe key in production means {@link MockPaymentProvider} is live: the
 * upgrade button works, every user gets Premium, and no money is taken. Nothing
 * errors. You find out from the revenue graph.
 */
@Configuration
public class BillingConfiguration {

    private static final Logger log = LoggerFactory.getLogger(BillingConfiguration.class);

    @Bean
    public PaymentProvider paymentProvider(
            Environment environment,
            @Value("${mindspace.stripe.secret-key:}") String secretKey,
            @Value("${mindspace.stripe.webhook-secret:}") String webhookSecret) {

        boolean stripeConfigured = !secretKey.isBlank() && !webhookSecret.isBlank();
        boolean productionProfile = Arrays.asList(environment.getActiveProfiles()).contains("prod");

        if (stripeConfigured) {
            return new StripePaymentProvider(secretKey, webhookSecret);
        }

        if (productionProfile) {
            throw new IllegalStateException("""
                    Refusing to start: the prod profile is active but Stripe is not \
                    configured.

                    The mock provider would hand out Premium to everybody and take no \
                    money, and nothing would report it. Set both of these and restart:

                      MINDSPACE_STRIPE_SECRET_KEY
                      MINDSPACE_STRIPE_WEBHOOK_SECRET

                    Both are required. A secret key without a webhook secret means \
                    checkout works and the platform never learns whether anybody paid.\
                    """);
        }

        log.warn("Stripe is not configured. Payments are in MOCK mode: subscriptions "
                + "activate immediately and no money is taken.");

        return new MockPaymentProvider();
    }
}
