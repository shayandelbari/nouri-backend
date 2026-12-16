package com.shayanalejandra.nouri.entity.notification;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * What a notification points to, e.g. ORDER + the order's id. Embedded inside Notification.
 * Not a URL on purpose: Android and the web each map the type to their own screen.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class NotificationTarget {
    private TargetType type;
    private String id; //id of the document of that type

    public enum TargetType {
        ORDER, REVIEW, RESTAURANT, CATEGORY_REQUEST, BRANCH, REPORT
    }
}
