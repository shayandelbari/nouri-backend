package com.shayanalejandra.nouri.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from the {@code stripe.*} keys in application.yaml.
 * The keys come from environment variables (STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET), never from the code or git.
 *
 * @param secretKey     secret API key (sk_test_... while developing): lets the backend create payments and refunds
 * @param webhookSecret signing secret of the webhook endpoint (whsec_...): proves a webhook call really comes from Stripe
 * @param currency      ISO currency code in lowercase, as Stripe expects it ("cad")
 */
@ConfigurationProperties(prefix = "stripe")
public record StripeProperties(String secretKey, String webhookSecret, String currency) {
}
