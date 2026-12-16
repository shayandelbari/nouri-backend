package com.shayanalejandra.nouri.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from the {@code orders.*} keys in application.yaml: the time limits of the order lifecycle
 * (see TransactionService). Durations are written like 15m, 1h.
 *
 * @param paymentTimeout how long an unpaid (PENDING_PAYMENT) order keeps its stock before OrderScheduler cancels it
 */
@ConfigurationProperties(prefix = "orders")
public record OrderProperties(Duration paymentTimeout) {
}
