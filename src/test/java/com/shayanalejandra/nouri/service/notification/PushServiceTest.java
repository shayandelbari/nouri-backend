package com.shayanalejandra.nouri.service.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

/** Unit tests for pushes: which devices are forgotten after a failure, and that nothing is ever thrown. */
@ExtendWith(MockitoExtension.class)
class PushServiceTest {

    private static final String UID = "uid-1";

    @Mock
    private FirebaseMessaging firebaseMessaging;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private PushService pushService;

    @Test
    void push_noDevices_sendsNothing() {
        userHasDevices();

        pushService.push(newOrder());

        verifyNoInteractions(firebaseMessaging);
    }

    @Test
    void push_unregisteredDevice_isForgotten_andOnlyThatOne() throws Exception {
        userHasDevices("good", "gone");
        fcmAnswers(success(), failure(MessagingErrorCode.UNREGISTERED));

        pushService.push(newOrder());

        verify(userRepository).removeDevice(UID, "gone");
        verify(userRepository, never()).removeDevice(UID, "good");
    }

    @Test
    void push_invalidArgument_keepsTheDevice() throws Exception {
        //May be a mistake in our message, not a bad device
        userHasDevices("d1");
        fcmAnswers(failure(MessagingErrorCode.INVALID_ARGUMENT));

        pushService.push(newOrder());

        verify(userRepository, never()).removeDevice(anyString(), anyString());
    }

    @Test
    void push_fcmDown_doesNotThrow() throws Exception {
        userHasDevices("d1");
        when(firebaseMessaging.sendEach(anyList())).thenThrow(new IllegalStateException("FCM is down"));

        assertThatCode(() -> pushService.push(newOrder())).doesNotThrowAnyException();
    }

    @Test
    void pushRefresh_isSentToEveryDevice() throws Exception {
        userHasDevices("d1", "d2");
        fcmAnswers(success(), success());

        pushService.pushRefresh(UID);

        verify(firebaseMessaging).sendEach(argThat(messages -> messages.size() == 2));
    }

    @Test
    void newOrder_usesTheOrdersChannel_andReviewsDoNot() {
        assertThat(PushService.channelOf(NotificationType.NEW_ORDER)).isEqualTo("orders");
        assertThat(PushService.channelOf(NotificationType.NEW_REVIEW)).isEqualTo("updates");
    }

    // -- help functions --

    private void userHasDevices(String... deviceIds) {
        User user = new User();
        user.setDeviceIds(List.of(deviceIds));
        when(userRepository.findById(UID)).thenReturn(Optional.of(user));
    }

    private void fcmAnswers(SendResponse... responses) throws FirebaseMessagingException {
        BatchResponse batch = mock(BatchResponse.class);
        when(batch.getResponses()).thenReturn(List.of(responses));
        when(firebaseMessaging.sendEach(anyList())).thenReturn(batch);
    }

    private static SendResponse success() {
        SendResponse response = mock(SendResponse.class);
        when(response.isSuccessful()).thenReturn(true);
        return response;
    }

    private static SendResponse failure(MessagingErrorCode code) {
        FirebaseMessagingException error = mock(FirebaseMessagingException.class);
        when(error.getMessagingErrorCode()).thenReturn(code);
        SendResponse response = mock(SendResponse.class);
        when(response.isSuccessful()).thenReturn(false);
        when(response.getException()).thenReturn(error);
        return response;
    }

    private static Notification newOrder() {
        Notification notification = new Notification();
        notification.setId("n1");
        notification.setRecipientUid(UID);
        notification.setType(NotificationType.NEW_ORDER);
        notification.setTitle("New order");
        notification.setBody("2 items");
        notification.setTarget(new NotificationTarget(TargetType.ORDER, "o1"));
        return notification;
    }
}
