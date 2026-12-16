package com.shayanalejandra.nouri.dto.transaction;

/**
 * What the app needs to show Stripe's payment sheet for an order.
 * clientSecret lets the app confirm this one payment from the phone; it can't create charges or refunds,
 * so it's safe to send to the client who owns the order (and only to them).
 */
public record PaymentResponse(
        String transactionId,
        String clientSecret,
        long amount, //cents, same as the order's total
        String currency
) {}
