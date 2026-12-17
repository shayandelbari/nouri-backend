package com.shayanalejandra.nouri.service.client;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.client.FavoriteRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tells the clients who favorited a branch that it posted food.
 * Its own class because @Async only works on calls that come from another bean (PostingService).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FavoriteNotifications {

    private static final ZoneId MONTREAL = ZoneId.of("America/Montreal");

    private final FavoriteRepository favoriteRepository;
    private final ClientRepository clientRepository;
    private final NotificationService notificationService;

    /**
     * Notifies the branch's followers of a published posting, on a background thread: there can be many of them,
     * and the restaurant shouldn't wait. Only those with notifyFavorites on, and not about food their own
     * allergen filter excludes. At most one per branch per day (the event key), even if it posts ten items.
     * Never throws: the posting is already published.
     */
    @Async("applicationTaskExecutor")
    public void notifyFollowers(Posting posting) {
        try {
            List<String> clientIds = favoriteRepository.findAllByBranchId(posting.getBranchId()).stream()
                    .map(Favorite::getClientId)
                    .toList();
            String eventKey = posting.getBranchId() + "_" + LocalDate.now(MONTREAL);
            String body = String.format(Locale.ENGLISH, "%s for $%.2f at %s, %s.", posting.getFoodName(),
                    posting.getPrice() / 100.0, posting.getRestaurantName(), posting.getBranchName());

            for (Client client : clientRepository.findAllByIds(clientIds).values()) {
                if (client.isNotifyFavorites() && !isExcluded(posting, client)) {
                    notificationService.notifyOnce(eventKey, client.getId(), NotificationType.FAVORITE_POSTED,
                            "New food at a favorite", body,
                            new NotificationTarget(TargetType.BRANCH, posting.getBranchId()));
                }
            }
        } catch (RuntimeException e) {
            log.error("Could not notify the followers of branch {}", posting.getBranchId(), e);
        }
    }

    /** Help function: true if the food contains, or may contain, something in the client's allergen filter */
    private static boolean isExcluded(Posting posting, Client client) {
        return client.getAllergenFilter().stream()
                .anyMatch(allergen -> posting.getAllergens().contains(allergen)
                        || posting.getMayContain().contains(allergen));
    }
}
