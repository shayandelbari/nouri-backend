package com.shayanalejandra.nouri.service.notification;

import java.time.Duration;
import java.util.List;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends a saved notification to the recipient's devices through Firebase Cloud Messaging (FCM).
 * Only called by NotificationService, after the inbox entry is saved: if the push fails, the entry is still there.
 * Its own class because @Async only works on calls that come from another bean.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {

    //Android notification channels. The app must create channels with exactly these ids
    static final String ORDERS_CHANNEL = "orders";
    static final String UPDATES_CHANNEL = "updates";

    private final FirebaseMessaging firebaseMessaging;
    private final UserRepository userRepository;

    /**
     * Sends the notification to every device of its recipient, on a background thread. Does nothing if they have none.
     * Never throws: nobody is waiting for the result, so problems are only logged.
     */
    @Async("applicationTaskExecutor") //Spring Boot's own thread pool
    public void push(Notification notification) {
        try {
            List<String> deviceIds = userRepository.findById(notification.getRecipientUid())
                    .map(User::getDeviceIds)
                    .orElse(List.of());
            if (deviceIds.isEmpty()) {
                return; //e.g. only uses the website
            }

            List<Message> messages = deviceIds.stream()
                    .map(deviceId -> toMessage(notification, deviceId))
                    .toList();
            //One answer per message, in the same order
            List<SendResponse> responses = firebaseMessaging.sendEach(messages).getResponses();

            for (int i = 0; i < responses.size(); i++) {
                if (!responses.get(i).isSuccessful()) {
                    handleFailure(notification, deviceIds.get(i), responses.get(i).getException());
                }
            }
        } catch (FirebaseMessagingException | RuntimeException e) {
            log.error("Could not push notification {}", notification.getId(), e);
        }
    }

    /**
     * Help function: forgets a device that no longer exists (UNREGISTERED: app uninstalled, or unused for months).
     * Any other error is only logged. INVALID_ARGUMENT too: it can also mean our message is wrong,
     * and then removing the device would unregister everybody
     */
    private void handleFailure(Notification notification, String deviceId, FirebaseMessagingException error) {
        if (error.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
            userRepository.removeDevice(notification.getRecipientUid(), deviceId);
        } else {
            log.warn("FCM refused notification {} for one device: {} {}", notification.getId(),
                    error.getMessagingErrorCode(), error.getMessage());
        }
    }

    /**
     * Help function: the FCM message for one device.
     * "notification" = the title and text, which Android shows by itself when the app is closed or in the background.
     * "data" = what the app reads to open the right screen and mark the entry as read. FCM only allows Strings here
     */
    private static Message toMessage(Notification notification, String deviceId) {
        boolean order = ORDERS_CHANNEL.equals(channelOf(notification.getType()));

        return Message.builder()
                .setFid(deviceId)
                .setNotification(com.google.firebase.messaging.Notification.builder()
                        .setTitle(notification.getTitle())
                        .setBody(notification.getBody())
                        .build())
                .putData("notificationId", notification.getId())
                .putData("type", notification.getType().name())
                .putData("targetType", notification.getTarget().getType().name())
                .putData("targetId", notification.getTarget().getId())
                .setAndroidConfig(AndroidConfig.builder()
                        //HIGH wakes a sleeping phone right away; NORMAL may wait until it's used again
                        .setPriority(order ? AndroidConfig.Priority.HIGH : AndroidConfig.Priority.NORMAL)
                        .setTtl(timeToLiveOf(notification.getType()).toMillis())
                        .setNotification(AndroidNotification.builder()
                                .setChannelId(channelOf(notification.getType()))
                                .build())
                        .build())
                .build();
    }

    /** Help function: the Android channel of each type. A switch so adding a type without handling it won't compile. */
    static String channelOf(NotificationType type) {
        return switch (type) {
            case NEW_ORDER, ORDER_CONFIRMED, ORDER_CANCELLED, ORDER_REFUNDED, PICKUP_ENDING_SOON -> ORDERS_CHANNEL;
            case NEW_REVIEW, RESTAURANT_APPROVED, RESTAURANT_REJECTED, RESTAURANT_SUSPENDED,
                 CATEGORY_REQUEST_ANSWERED, FAVORITE_POSTED, RESTAURANT_FLAGGED -> UPDATES_CHANNEL;
        };
    }

    /** Help function: how long FCM keeps trying when the phone is off. After that, only the inbox has it */
    static Duration timeToLiveOf(NotificationType type) {
        return switch (type) {
            case PICKUP_ENDING_SOON -> Duration.ofMinutes(30); //useless once pickup has closed
            case FAVORITE_POSTED -> Duration.ofHours(3); //the food is probably gone by then
            default -> Duration.ofDays(1);
        };
    }
}
