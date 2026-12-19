package com.shayanalejandra.nouri.service.notification;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.Transaction;
import com.shayanalejandra.nouri.dto.notification.NotificationResponse;
import com.shayanalejandra.nouri.dto.notification.UnreadCountResponse;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.notification.NotificationRepository;
import com.shayanalejandra.nouri.security.Ownership;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Notifications (notifications/{id}), the same for every role.
 * Other services call notify/notifyOnce where an event happens (order paid, review created...);
 * the rest is the signed-in user reading its own inbox.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Duration RETENTION = Duration.ofDays(30);
    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final PushService pushService;

    // ------------------------------------------------------------------ sending (called by other services)

    /**
     * Adds a notification to a user's inbox, then pushes it to their devices. In that order: a push can't be
     * taken back, so it must never announce something that wasn't saved.
     * For events that can happen again for the same thing, e.g. a restaurant approved, suspended, then approved again.
     * Never throws: a failed notification must not break the order or review that caused it.
     */
    public void notify(String recipientUid, NotificationType type, String title, String body,
                       NotificationTarget target) {
        try {
            Notification saved = notificationRepository.save(
                    newNotification(recipientUid, type, title, body, target));
            pushService.push(saved);
        } catch (RuntimeException e) {
            log.error("Could not notify {} of {}", recipientUid, type, e);
        }
    }

    /**
     * Same as notify, but at most once per recipient + type + eventKey (e.g. the order's id), however often it's called.
     * The document id is built from those three, and create() refuses an id that already exists
     * (so nothing is pushed either): a job that runs every minute still reminds a client only once. Never throws either.
     */
    public void notifyOnce(String eventKey, String recipientUid, NotificationType type, String title, String body,
                           NotificationTarget target) {
        try {
            Notification saved = notificationRepository.create(idFor(recipientUid, type, eventKey),
                    newNotification(recipientUid, type, title, body, target));
            pushService.push(saved);
        } catch (DocumentAlreadyExistsException e) {
            log.debug("{} was already notified of {} {}", recipientUid, type, eventKey);
        } catch (RuntimeException e) {
            log.error("Could not notify {} of {} {}", recipientUid, type, eventKey, e);
        }
    }

    /**
     * The first half of notifyOnce, inside the caller's Firestore transaction: the entry is saved together with
     * the rest of that transaction, or not at all. Unlike notify, a failure here does cancel the caller's work.
     * Nothing is pushed yet: call pushRecorded with the result after the transaction has finished.
     */
    public Notification record(Transaction transaction, String eventKey, String recipientUid, NotificationType type,
                               String title, String body, NotificationTarget target) {
        Notification notification = newNotification(recipientUid, type, title, body, target);
        notification.setId(idFor(recipientUid, type, eventKey));
        notificationRepository.save(transaction, notification);
        return notification;
    }

    /** The second half: pushes what record saved. Never throws. */
    public void pushRecorded(Notification notification) {
        try {
            pushService.push(notification);
        } catch (RuntimeException e) {
            log.error("Could not push notification {}", notification.getId(), e);
        }
    }

    /** Makes the user's phones load the open screen again. Nothing is shown or saved. Never throws. */
    public void refreshPhones(String uid) {
        try {
            pushService.pushRefresh(uid);
        } catch (RuntimeException e) {
            log.error("Could not refresh the phones of {}", uid, e);
        }
    }

    // ------------------------------------------------------------------ the caller's inbox

    /** One page of the caller's notifications, newest first. before = null for the first page. limit is kept within 1-50. */
    public List<NotificationResponse> getMyNotifications(String uid, Instant before, int limit) {
        int pageSize = Math.clamp(limit, 1, MAX_PAGE_SIZE);
        Timestamp cursor = before == null ? null : toTimestamp(before);

        return notificationRepository.findPageByRecipientUid(uid, cursor, pageSize).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    /** The badge number. */
    public UnreadCountResponse getMyUnreadCount(String uid) {
        return new UnreadCountResponse(notificationRepository.countUnreadByRecipientUid(uid));
    }

    /** Marks one as read. 404 if it doesn't exist, 403 if it's someone else's. Already read = nothing to do. */
    public void markRead(String notificationId, String uid) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        Ownership.requireUser(notification.getRecipientUid(), uid, "notification");

        if (!notification.isRead()) {
            notificationRepository.markRead(notificationId);
        }
    }

    /** Marks all of the caller's notifications as read. */
    public void markAllRead(String uid) {
        notificationRepository.markAllReadByRecipientUid(uid);
    }

    // ------------------------------------------------------------------ system (NotificationScheduler)

    /** Deletes the notifications older than RETENTION. Returns how many. */
    public int deleteExpired() {
        return notificationRepository.deleteExpired(Timestamp.now());
    }

    // ------------------------------------------------------------------ help functions

    /** Help function: the predictable id that makes a notification unique per recipient + type + event */
    private static String idFor(String recipientUid, NotificationType type, String eventKey) {
        return recipientUid + "_" + type.name() + "_" + eventKey;
    }

    /** Help function: a new unread notification that expires after RETENTION */
    private static Notification newNotification(String recipientUid, NotificationType type, String title, String body,
                                                NotificationTarget target) {
        Notification notification = new Notification();
        notification.setRecipientUid(recipientUid);
        notification.setType(type);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setTarget(target);
        notification.setExpiresAt(toTimestamp(Instant.now().plus(RETENTION)));
        return notification;
    }

    /** Help function: java.time.Instant -> Firestore's Timestamp (same as PostingService) */
    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.ofTimeSecondsAndNanos(instant.getEpochSecond(), instant.getNano());
    }
}
