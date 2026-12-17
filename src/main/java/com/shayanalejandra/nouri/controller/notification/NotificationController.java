package com.shayanalejandra.nouri.controller.notification;

import java.time.Instant;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.notification.NotificationResponse;
import com.shayanalejandra.nouri.dto.notification.UnreadCountResponse;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;

/**
 * The signed-in caller's notification inbox (the bell).
 * No role annotation on purpose: it's the same for every role, and a suspended account
 * (which has no role, see UserRoleConverter) must still be able to read why it was suspended.
 * The uid comes from the verified token, so callers only ever reach their own inbox.
 */
@RestController
@RequestMapping("/api/me/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * Newest first. For the next page, send the createdAt of the last one received:
     * GET /api/me/notifications?before=2026-12-16T21:00:00.123456Z
     */
    @GetMapping
    public List<NotificationResponse> getMyNotifications(@CurrentUid String uid,
                                                         @RequestParam(required = false) Instant before,
                                                         @RequestParam(defaultValue = "20") int limit) {
        return notificationService.getMyNotifications(uid, before, limit);
    }

    /** The badge number. Cheap, so this is the one the web polls. */
    @GetMapping("/unread-count")
    public UnreadCountResponse getMyUnreadCount(@CurrentUid String uid) {
        return notificationService.getMyUnreadCount(uid);
    }

    /** 204 No Content. 404 if it doesn't exist, 403 if it's someone else's. */
    @PatchMapping("/{id}/read")
    public ResponseEntity<Void> markRead(@CurrentUid String uid, @PathVariable String id) {
        notificationService.markRead(id, uid);
        return ResponseEntity.noContent().build();
    }

    /** 204 No Content. Marks everything as read. */
    @PatchMapping("/read")
    public ResponseEntity<Void> markAllRead(@CurrentUid String uid) {
        notificationService.markAllRead(uid);
        return ResponseEntity.noContent().build();
    }
}
