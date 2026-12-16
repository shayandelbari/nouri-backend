package com.shayanalejandra.nouri.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.stripe.StripeClient;

/**
 * Creates the single StripeClient the backend uses (only PaymentService calls it).
 * StripeClient holds its own key, so nothing is stored in the global Stripe.apiKey.
 */
@Configuration
@EnableConfigurationProperties(StripeProperties.class)
public class StripeConfig {

    private static final Logger log = LoggerFactory.getLogger(StripeConfig.class);

    @Bean
    public StripeClient stripeClient(StripeProperties props) {
        //The app still starts without a key (e.g. working on other features), but every Stripe call will fail with a 502
        if (props.secretKey() == null || props.secretKey().isBlank()) {
            log.warn("STRIPE_SECRET_KEY is not set: payments and refunds will fail until it is");
        }
        return new StripeClient(props.secretKey() == null ? "" : props.secretKey());
    }
}
