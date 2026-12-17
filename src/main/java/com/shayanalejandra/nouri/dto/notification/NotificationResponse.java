package com.shayanalejandra.nouri.dto.notification;

import java.time.Instant;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;

/**
 * One entry of the caller's inbox. recipientUid and expiresAt stay on the server.
 * createdAt is also the cursor: send the last one back as ?before= to get the next page.
 */
public record NotificationResponse(
        String id,
        Notification.NotificationType type,
        String title,
        String body,
        TargetResponse target,
        boolean read,
        Instant createdAt
) {

    /** What to open when it's tapped. Each app maps the type to its own screen. */
    public record TargetResponse(NotificationTarget.TargetType type, String id) {
    }

    public static NotificationResponse from(Notification notification) {
        NotificationTarget target = notification.getTarget();
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                target == null ? null : new TargetResponse(target.getType(), target.getId()),
                notification.isRead(),
                toInstant(notification.getCreatedAt()));
    }

    /** Firestore's Timestamp -> java.time.Instant (same as MeResponse). */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
