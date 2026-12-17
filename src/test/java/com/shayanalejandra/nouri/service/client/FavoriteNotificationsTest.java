package com.shayanalejandra.nouri.service.client;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.client.FavoriteRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

/** Unit tests for favorite alerts: who gets them and who doesn't. */
@ExtendWith(MockitoExtension.class)
class FavoriteNotificationsTest {

    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private ClientRepository clientRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private FavoriteNotifications favoriteNotifications;

    @Test
    void follower_withAlertsOn_isNotified_oncePerBranchAndDay() {
        branchIsFollowedBy(client(true));

        favoriteNotifications.notifyFollowers(posting());

        verify(notificationService).notifyOnce(startsWith("branch-1_20"), eq("client-1"),
                eq(NotificationType.FAVORITE_POSTED), any(), contains("Croissant for $3.00"),
                eq(new NotificationTarget(TargetType.BRANCH, "branch-1")));
    }

    @Test
    void follower_withAlertsOff_isNotNotified() {
        branchIsFollowedBy(client(false));

        favoriteNotifications.notifyFollowers(posting());

        verifyNoInteractions(notificationService);
    }

    @Test
    void follower_whoFiltersAnAllergenTheFoodMayContain_isNotNotified() {
        Client client = client(true);
        client.setAllergenFilter(List.of(Allergen.PEANUTS));
        branchIsFollowedBy(client);

        favoriteNotifications.notifyFollowers(posting()); //may contain peanuts

        verifyNoInteractions(notificationService);
    }

    private void branchIsFollowedBy(Client client) {
        when(favoriteRepository.findAllByBranchId("branch-1"))
                .thenReturn(List.of(new Favorite("client-1", "branch-1", "restaurant-1")));
        when(clientRepository.findAllByIds(List.of("client-1"))).thenReturn(Map.of("client-1", client));
    }

    private static Client client(boolean notifyFavorites) {
        Client client = new Client();
        client.setId("client-1");
        client.setNotifyFavorites(notifyFavorites);
        return client;
    }

    private static Posting posting() {
        Posting posting = new Posting();
        posting.setBranchId("branch-1");
        posting.setFoodName("Croissant");
        posting.setPrice(300);
        posting.setRestaurantName("Boulangerie");
        posting.setBranchName("Plateau");
        posting.setMayContain(List.of(Allergen.PEANUTS));
        return posting;
    }
}
