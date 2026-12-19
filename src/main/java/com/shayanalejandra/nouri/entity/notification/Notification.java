package com.shayanalejandra.nouri.entity.notification;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

/**
 * One entry in a user's notification inbox (notifications/{id}): the bell list and its unread badge.
 * It only points to something (target); the order, review... itself stays the source of truth.
 * Not to be confused with com.google.firebase.messaging.Notification, the text part of a push message.
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Notification extends BaseEntity {
    private String recipientUid; //users/{uid}, any role
    private NotificationType type;
    private String title;
    private String body; //can appear on a lock screen: never put the pickup code here
    private NotificationTarget target;
    private boolean read;
    private Timestamp expiresAt; //old notifications are deleted after this

    public enum NotificationType {
        //-- to restaurants --
        NEW_ORDER,
        NEW_REVIEW,
        RESTAURANT_APPROVED,
        RESTAURANT_REJECTED,
        RESTAURANT_SUSPENDED,
        CATEGORY_REQUEST_ANSWERED,
        //ORDER_NO_SHOW (below) goes to the restaurant too

        //-- to clients --
        ORDER_CONFIRMED,
        ORDER_CANCELLED, //by the restaurant, or not paid in time
        ORDER_REFUNDED, //the payment arrived after the order was cancelled
        PICKUP_ENDING_SOON,
        ORDER_PICKED_UP,
        ORDER_NO_SHOW, //pickup time over, sent to the client and the restaurant
        FAVORITE_POSTED,

        //-- to admins --
        RESTAURANT_FLAGGED //too many open reports
    }
}
