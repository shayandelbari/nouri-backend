package com.shayanalejandra.nouri.service.order;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.TransactionItem;
import com.shayanalejandra.nouri.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;

/**
 * Who is told what about an order. TransactionService decides when; this class only holds the texts,
 * so they don't get mixed with the order rules.
 * Every order event happens once, so the order's id is the event key (see NotificationService.notifyOnce).
 */
@Component
@RequiredArgsConstructor
public class OrderNotifications {

    private static final DateTimeFormatter PICKUP_TIME =
            DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH).withZone(ZoneId.of("America/Montreal"));

    private final NotificationService notificationService;

    /**
     * Restaurant: "New order". Saved inside the Firestore transaction that marks the order PAID, so there is never
     * a paid order without its notification. Push the result with pushNewOrder once that transaction has finished.
     */
    public Notification recordNewOrder(com.google.cloud.firestore.Transaction tx, Transaction order) {
        int quantity = order.getItems().stream().mapToInt(TransactionItem::getQuantity).sum();
        String body = quantity + (quantity == 1 ? " item" : " items")
                + String.format(Locale.ENGLISH, ", $%.2f", order.getTotal() / 100.0)
                + (order.getBranchName() == null ? "" : " at " + order.getBranchName())
                + pickupBy(order);

        return notificationService.record(tx, order.getId(), order.getRestaurantId(), NotificationType.NEW_ORDER,
                "New order", body, target(order));
    }

    /** Sends the push of recordNewOrder. Never inside the transaction: Firestore may run that more than once. */
    public void pushNewOrder(Notification newOrder) {
        notificationService.pushRecorded(newOrder);
    }

    /** Client: the payment went through. The pickup code is in the order, not here (lock screens). */
    public void orderConfirmed(Transaction order) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.ORDER_CONFIRMED,
                "Order confirmed",
                "Your order from " + order.getRestaurantName() + " is confirmed" + pickupBy(order)
                        + " Open it to see your pickup code.",
                target(order));
    }

    /** Client: the restaurant cancelled. "Will be": if Stripe is down the refund is retried later. */
    public void cancelledByRestaurant(Transaction order, String reason) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.ORDER_CANCELLED,
                "Order cancelled",
                order.getRestaurantName() + " cancelled your order."
                        + (order.getPaidAt() == null ? "" : " You will be refunded in full.")
                        + " Reason: " + reason,
                target(order));
    }

    /** Client: the unpaid order ran out of time (TransactionService.expireUnpaidOrders). */
    public void notPaidInTime(Transaction order) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.ORDER_CANCELLED,
                "Order cancelled",
                "Your order from " + order.getRestaurantName()
                        + " wasn't paid in time, so it was cancelled. You weren't charged.",
                target(order));
    }

    /** Client: the restaurant confirmed the pickup code. */
    public void pickedUp(Transaction order) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.ORDER_PICKED_UP,
                "Order picked up",
                "Enjoy your food from " + order.getRestaurantName() + "! You can leave a review in your orders.",
                target(order));
    }

    /** Client and restaurant: the pickup time is over and nobody came. */
    public void notPickedUp(Transaction order) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.ORDER_NO_SHOW,
                "Order not picked up",
                "The pickup time of your order from " + order.getRestaurantName()
                        + " is over. Orders that aren't picked up aren't refunded.",
                target(order));
        notificationService.notifyOnce(order.getId(), order.getRestaurantId(), NotificationType.ORDER_NO_SHOW,
                "Order not picked up",
                "The client didn't come in time for an order"
                        + (order.getBranchName() == null ? "." : " at " + order.getBranchName() + "."),
                target(order));
    }

    /**
     * Restaurant: it handled this order itself, so there's nothing to tell it. But it may have done that on the website
     * or on another phone, and its other phones must stop showing the order as waiting.
     */
    public void refreshRestaurant(Transaction order) {
        notificationService.refreshPhones(order.getRestaurantId());
    }

    /** Client: the payment arrived after the order was cancelled, so it goes back. */
    public void latePaymentRefunded(Transaction order) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.ORDER_REFUNDED,
                "Payment refunded",
                "Your order from " + order.getRestaurantName()
                        + " was already cancelled when your payment arrived. You will be refunded in full.",
                target(order));
    }

    /** Client: the order is still waiting and pickup closes soon. Safe to call every minute: it's sent once. */
    public void pickupEndingSoon(Transaction order) {
        notificationService.notifyOnce(order.getId(), order.getClientId(), NotificationType.PICKUP_ENDING_SOON,
                "Pickup closes soon",
                "Your order from " + order.getRestaurantName() + " is waiting for you" + pickupBy(order),
                target(order));
    }

    private static NotificationTarget target(Transaction order) {
        return new NotificationTarget(TargetType.ORDER, order.getId());
    }

    /** Help function: ". Pickup until Dec 17, 18:30." in Montreal time, or just "." */
    private static String pickupBy(Transaction order) {
        Timestamp end = order.getPickupEnd();
        return end == null ? "."
                : ". Pickup until " + PICKUP_TIME.format(Instant.ofEpochSecond(end.getSeconds())) + ".";
    }
}
