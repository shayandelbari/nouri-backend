package com.shayanalejandra.nouri.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from the {@code orders.*} keys in application.yaml: the time limits of the order lifecycle
 * (see TransactionService). Durations are written like 15m, 1h.
 *
 * @param paymentTimeout how long an unpaid (PENDING_PAYMENT) order keeps its stock before OrderScheduler cancels it
 * @param pickupWindow how long after the payment a PAID order can be picked up, at most: pickupEnd = paidAt + pickupWindow,
 *                     or earlier when the food expires or the branch closes first
 * @param minPickupWindow the shortest pickup window allowed: checkout and payment are refused with less time left
 * @param pickupReminder how long before pickupEnd the client of a PAID order is reminded to pick it up
 */
@ConfigurationProperties(prefix = "orders")
public record OrderProperties(Duration paymentTimeout, Duration pickupWindow, Duration minPickupWindow,
                              Duration pickupReminder) {
}
