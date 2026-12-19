package com.shayanalejandra.nouri.service.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.AdditionalMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.TransactionItem;
import com.shayanalejandra.nouri.service.notification.NotificationService;

/** Unit tests for the order texts: the right person, and what the message says. */
@ExtendWith(MockitoExtension.class)
class OrderNotificationsTest {

    private static final NotificationTarget ORDER = new NotificationTarget(TargetType.ORDER, "o1");

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private OrderNotifications orderNotifications;

    @Test
    void recordNewOrder_goesToTheRestaurant_withMontrealTime() {
        com.google.cloud.firestore.Transaction tx = mock(com.google.cloud.firestore.Transaction.class);

        orderNotifications.recordNewOrder(tx, order());

        //23:30 UTC = 18:30 in Montreal in winter
        verify(notificationService).record(tx, "o1", "restaurant-1", NotificationType.NEW_ORDER, "New order",
                "2 items, $11.50 at Plateau. Pickup until Dec 17, 18:30.", ORDER);
    }

    @Test
    void orderConfirmed_goesToTheClient_withoutThePickupCode() {
        orderNotifications.orderConfirmed(order());

        verify(notificationService).notifyOnce(eq("o1"), eq("client-1"), eq(NotificationType.ORDER_CONFIRMED),
                anyString(), AdditionalMatchers.not(contains("123456")), eq(ORDER));
    }

    @Test
    void cancelledByRestaurant_mentionsTheRefund_onlyIfItWasPaid() {
        Transaction paid = order();
        paid.setPaidAt(Timestamp.now());

        orderNotifications.cancelledByRestaurant(paid, "Out of bread");
        verify(notificationService).notifyOnce(any(), eq("client-1"), eq(NotificationType.ORDER_CANCELLED), any(),
                eq("Boulangerie cancelled your order. You will be refunded in full. Reason: Out of bread"), any());

        orderNotifications.cancelledByRestaurant(order(), "Out of bread");
        verify(notificationService).notifyOnce(any(), eq("client-1"), eq(NotificationType.ORDER_CANCELLED), any(),
                eq("Boulangerie cancelled your order. Reason: Out of bread"), any());
    }

    @Test
    void notPickedUp_tellsTheClientAndTheRestaurant() {
        orderNotifications.notPickedUp(order());

        verify(notificationService).notifyOnce(eq("o1"), eq("client-1"), eq(NotificationType.ORDER_NO_SHOW),
                anyString(), contains("aren't refunded"), eq(ORDER));
        verify(notificationService).notifyOnce(eq("o1"), eq("restaurant-1"), eq(NotificationType.ORDER_NO_SHOW),
                anyString(), contains("at Plateau"), eq(ORDER));
    }

    @Test
    void pickedUp_and_notPaidInTime_goToTheClient() {
        orderNotifications.pickedUp(order());
        orderNotifications.notPaidInTime(order());

        verify(notificationService).notifyOnce(eq("o1"), eq("client-1"), eq(NotificationType.ORDER_PICKED_UP),
                anyString(), contains("Boulangerie"), eq(ORDER));
        verify(notificationService).notifyOnce(eq("o1"), eq("client-1"), eq(NotificationType.ORDER_CANCELLED),
                anyString(), contains("wasn't paid in time"), eq(ORDER));
    }

    private static Transaction order() {
        Transaction order = new Transaction();
        order.setId("o1");
        order.setClientId("client-1");
        order.setRestaurantId("restaurant-1");
        order.setRestaurantName("Boulangerie");
        order.setBranchName("Plateau");
        order.setPickupCode("123456");
        order.setTotal(1150);
        order.setPickupEnd(Timestamp.ofTimeSecondsAndNanos(Instant.parse("2026-12-17T23:30:00Z").getEpochSecond(), 0));
        order.setItems(List.of(new TransactionItem("p1", "f1", "Food", 575, 1000, 2)));
        return order;
    }
}
