package com.shayanalejandra.nouri.service.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.Transaction;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.FirestoreAccessException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.notification.NotificationRepository;

/** Unit tests for notifications: sending never breaks the caller, and you can only touch your own inbox. */
@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final String UID = "uid-1";
    private static final NotificationTarget ORDER = new NotificationTarget(TargetType.ORDER, "o1");

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private PushService pushService;

    @InjectMocks
    private NotificationService notificationService;

    // -- sending --

    @Test
    void notify_savesAnUnreadNotification_thatExpiresIn30Days() {
        notificationService.notify(UID, NotificationType.NEW_ORDER, "New order", "2 items", ORDER);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(saved.capture());
        assertThat(saved.getValue().getId()).isNull(); //Firestore generates it
        assertThat(saved.getValue().getRecipientUid()).isEqualTo(UID);
        assertThat(saved.getValue().getTarget()).isEqualTo(ORDER);
        assertThat(saved.getValue().isRead()).isFalse();
        assertThat(saved.getValue().getExpiresAt().getSeconds())
                .isCloseTo(Instant.now().plus(Duration.ofDays(30)).getEpochSecond(),
                        within(60L));
    }

    @Test
    void notify_firestoreDown_doesNotThrow() {
        when(notificationRepository.save(any(Notification.class)))
                .thenThrow(new FirestoreAccessException("Firestore call failed", null));

        assertThatCode(() -> notificationService.notify(UID, NotificationType.NEW_ORDER, "t", "b", ORDER))
                .doesNotThrowAnyException();
        verifyNoInteractions(pushService); //not saved = not pushed
    }

    @Test
    void notifyOnce_usesAPredictableId() {
        notificationService.notifyOnce("o1", UID, NotificationType.PICKUP_ENDING_SOON, "t", "b", ORDER);

        verify(notificationRepository).create(eq("uid-1_PICKUP_ENDING_SOON_o1"), any(Notification.class));
    }

    @Test
    void notifyOnce_alreadySent_doesNotThrow() {
        when(notificationRepository.create(anyString(), any(Notification.class)))
                .thenThrow(new DocumentAlreadyExistsException("already exists", null));

        assertThatCode(() -> notificationService.notifyOnce("o1", UID, NotificationType.PICKUP_ENDING_SOON,
                "t", "b", ORDER)).doesNotThrowAnyException();
        verifyNoInteractions(pushService); //no second push
    }

    @Test
    void notify_pushesWhatWasSaved() {
        Notification saved = notification(UID, false);
        when(notificationRepository.save(any(Notification.class))).thenReturn(saved);

        notificationService.notify(UID, NotificationType.NEW_ORDER, "t", "b", ORDER);

        verify(pushService).push(saved);
    }

    @Test
    void record_savesInsideTheTransaction_andDoesNotPushYet() {
        Transaction tx = mock(Transaction.class);

        Notification recorded = notificationService.record(tx, "o1", UID, NotificationType.NEW_ORDER, "t", "b", ORDER);

        assertThat(recorded.getId()).isEqualTo("uid-1_NEW_ORDER_o1");
        verify(notificationRepository).save(tx, recorded);
        verifyNoInteractions(pushService);
    }

    // -- inbox --

    @Test
    void getMyNotifications_keepsLimitBetween1And50_andConvertsTheCursor() {
        Instant before = Instant.parse("2026-12-16T21:00:00.123456Z");

        notificationService.getMyNotifications(UID, before, 1000);
        verify(notificationRepository).findPageByRecipientUid(UID,
                Timestamp.ofTimeSecondsAndNanos(before.getEpochSecond(), before.getNano()), 50);

        notificationService.getMyNotifications(UID, null, 0);
        verify(notificationRepository).findPageByRecipientUid(UID, null, 1);
    }

    @Test
    void markRead_own_isMarked() {
        when(notificationRepository.findById("n1")).thenReturn(Optional.of(notification(UID, false)));

        notificationService.markRead("n1", UID);

        verify(notificationRepository).markRead("n1");
    }

    @Test
    void markRead_alreadyRead_writesNothing() {
        when(notificationRepository.findById("n1")).thenReturn(Optional.of(notification(UID, true)));

        notificationService.markRead("n1", UID);

        verify(notificationRepository, never()).markRead(anyString());
    }

    @Test
    void markRead_someoneElses_isForbidden() {
        when(notificationRepository.findById("n1")).thenReturn(Optional.of(notification("other", false)));

        assertThatThrownBy(() -> notificationService.markRead("n1", UID)).isInstanceOf(ForbiddenException.class);
        verify(notificationRepository, never()).markRead(anyString());
    }

    @Test
    void markRead_missing_isNotFound() {
        when(notificationRepository.findById("n1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.markRead("n1", UID)).isInstanceOf(NotFoundException.class);
    }

    private static Notification notification(String recipientUid, boolean read) {
        Notification notification = new Notification();
        notification.setId("n1");
        notification.setRecipientUid(recipientUid);
        notification.setRead(read);
        return notification;
    }
}
