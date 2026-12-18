package com.shayanalejandra.nouri.dto.transaction;

import java.time.Instant;
import java.util.List;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.TransactionItem;

/**
 * An order and its receipt. stripePaymentIntentId stays on the server.
 * pickupCode is only shown to the client: the restaurant has to get it from the client at pickup.
 */
public record TransactionResponse(
        String id,
        String clientId,
        String restaurantId,
        String branchId,
        String restaurantName,
        String branchName,
        List<TransactionItem> items, //embedded snapshot, returned as-is (like Location in ClientResponse)
        long subtotal, //cents
        long gst,
        long qst,
        long platformFee,
        long total,
        Transaction.TransactionStatus status,
        String pickupCode,
        Instant pickupEnd,
        Transaction.PickupLimit pickupLimit, //what ends pickup early: the food expires or the branch closes
        long refundedAmount,
        Instant paidAt,
        Instant pickedUpAt,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt
) {

    /** showPickupCode: true for the client who placed the order, false for the restaurant. */
    public static TransactionResponse from(Transaction transaction, boolean showPickupCode) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getClientId(),
                transaction.getRestaurantId(),
                transaction.getBranchId(),
                transaction.getRestaurantName(),
                transaction.getBranchName(),
                transaction.getItems(),
                transaction.getSubtotal(),
                transaction.getGst(),
                transaction.getQst(),
                transaction.getPlatformFee(),
                transaction.getTotal(),
                transaction.getStatus(),
                showPickupCode ? transaction.getPickupCode() : null,
                toInstant(transaction.getPickupEnd()),
                transaction.getPickupLimit(),
                transaction.getRefundedAmount(),
                toInstant(transaction.getPaidAt()),
                toInstant(transaction.getPickedUpAt()),
                toInstant(transaction.getCancelledAt()),
                transaction.getCancellationReason(),
                toInstant(transaction.getCreatedAt()));
    }

    /** Firestore's Timestamp -> java.time.Instant (same as MeResponse). */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
