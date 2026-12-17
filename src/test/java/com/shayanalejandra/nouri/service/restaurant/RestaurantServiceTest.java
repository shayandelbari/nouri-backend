package com.shayanalejandra.nouri.service.restaurant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.restaurant.RestaurantRequest;
import com.shayanalejandra.nouri.dto.restaurant.RestaurantStatusRequest;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.feedback.ReportService;
import com.shayanalejandra.nouri.service.identity.UserService;
import com.shayanalejandra.nouri.service.notification.NotificationService;
import com.shayanalejandra.nouri.service.storage.StorageService;

/** Unit tests for restaurant profiles and their admin lifecycle (PENDING -> APPROVED/REJECTED, APPROVED <-> SUSPENDED). */
@ExtendWith(MockitoExtension.class)
class RestaurantServiceTest {

    private static final String OWNER = "restaurant-1";
    private static final String ADMIN = "admin-1";
    private static final String LOGO = "images/restaurant-1/logo.png";
    private static final String OLD_LOGO = "images/restaurant-1/old.png";

    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private PostingRepository postingRepository;
    @Mock
    private RestaurantCategoryService restaurantCategoryService;
    @Mock
    private UserService userService;
    @Mock
<<<<<<< HEAD
    private StorageService storageService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private ReportService reportService;
=======
    private NotificationService notificationService;
    @Mock
    private ReportService reportService;
    @Mock
    private StorageService storageService;
>>>>>>> 4efe22ee90497470e237440841687aaa1074bb83

    @InjectMocks
    private RestaurantService restaurantService;

    // -- profile --

    @Test
    void createRestaurantProfile_twiceIsConflict_andNotMarkedComplete() {
        when(restaurantRepository.create(eq(OWNER), any(Restaurant.class)))
                .thenThrow(new DocumentAlreadyExistsException("restaurants/restaurant-1 already exists", null));

        assertThatThrownBy(() -> restaurantService.createRestaurantProfile(OWNER,
                new RestaurantRequest("Resto", null, LOGO, "cat-1")))
                .isInstanceOf(ConflictException.class);
        verify(userService, never()).markProfileComplete(anyString());
    }

    @Test
    void updateMyRestaurant_rejected_goesBackToPending_andRenamesBranches() {
        Restaurant restaurant = restaurant(Restaurant.RestaurantStatus.REJECTED);
        restaurant.setStatusReason("Missing phone");
        Branch branch = new Branch();
        when(restaurantRepository.findById(OWNER)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(branchRepository.findAllByRestaurantId(OWNER)).thenReturn(List.of(branch));

        restaurantService.updateMyRestaurant(OWNER, new RestaurantRequest("  New name ", "555", LOGO, "cat-1"));

        assertThat(restaurant.getStatus()).isEqualTo(Restaurant.RestaurantStatus.PENDING);
        assertThat(restaurant.getStatusReason()).isNull();
        assertThat(branch.getRestaurantName()).isEqualTo("New name"); //trimmed and copied into the branch
        verify(branchRepository).save(branch);
    }

    // -- logo --

    @Test
    void createRestaurantProfile_savesTheCheckedLogo() {
        Image logo = new Image(LOGO, "https://example.test/logo.png");
        when(storageService.getOwnedImage(OWNER, LOGO)).thenReturn(logo);
        when(restaurantRepository.create(eq(OWNER), any(Restaurant.class)))
                .thenAnswer(invocation -> invocation.getArgument(1));

        assertThat(restaurantService.createRestaurantProfile(OWNER,
                new RestaurantRequest("Resto", null, LOGO, "cat-1")).logo()).isEqualTo(logo);
    }

    @Test
    void createRestaurantProfile_logoNotMine_isRefused_andNothingIsSaved() {
        when(storageService.getOwnedImage(OWNER, "images/restaurant-2/logo.png"))
                .thenThrow(new ForbiddenException("This image belongs to another restaurant"));

        assertThatThrownBy(() -> restaurantService.createRestaurantProfile(OWNER,
                new RestaurantRequest("Resto", null, "images/restaurant-2/logo.png", "cat-1")))
                .isInstanceOf(ForbiddenException.class);
        verify(restaurantRepository, never()).create(anyString(), any(Restaurant.class));
    }

    @Test
    void updateMyRestaurant_newLogo_replacesIt_andDeletesTheOldFileAfterSaving() {
        Restaurant restaurant = restaurant(Restaurant.RestaurantStatus.APPROVED);
        restaurant.setLogo(new Image(OLD_LOGO, "old-url"));
        Image newLogo = new Image(LOGO, "new-url");
        when(restaurantRepository.findById(OWNER)).thenReturn(Optional.of(restaurant));
        when(storageService.getOwnedImage(OWNER, LOGO)).thenReturn(newLogo);
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        restaurantService.updateMyRestaurant(OWNER, new RestaurantRequest("Resto", null, LOGO, "cat-1"));

        assertThat(restaurant.getLogo()).isEqualTo(newLogo);
        //Saved first: if the save failed, the old logo must still exist
        InOrder order = inOrder(restaurantRepository, storageService);
        order.verify(restaurantRepository).save(restaurant);
        order.verify(storageService).deleteImage(OWNER, OLD_LOGO);
    }

    @Test
    void updateMyRestaurant_sameLogo_isNotCheckedOrDeleted() {
        Restaurant restaurant = restaurant(Restaurant.RestaurantStatus.APPROVED);
        restaurant.setLogo(new Image(LOGO, "url"));
        when(restaurantRepository.findById(OWNER)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        restaurantService.updateMyRestaurant(OWNER, new RestaurantRequest("Resto", null, LOGO, "cat-1"));

        verify(storageService, never()).getOwnedImage(anyString(), anyString());
        verify(storageService, never()).deleteImage(anyString(), anyString());
    }

    // -- admin lifecycle --

    @Test
    void approve_pending_becomesApproved() {
        Restaurant restaurant = restaurant(Restaurant.RestaurantStatus.PENDING);
        when(restaurantRepository.findById(OWNER)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(restaurantService.approveRestaurant(OWNER).status())
                .isEqualTo(Restaurant.RestaurantStatus.APPROVED);
        verify(notificationService).notify(eq(OWNER), eq(NotificationType.RESTAURANT_APPROVED), anyString(),
                anyString(), eq(new NotificationTarget(TargetType.RESTAURANT, OWNER)));
    }

    @Test
    void suspend_approved_tellsTheOwnerWhy_andStopsItsSales() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.APPROVED)));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        restaurantService.suspendRestaurant(OWNER, new RestaurantStatusRequest("3 open reports"));

        verify(notificationService).notify(eq(OWNER), eq(NotificationType.RESTAURANT_SUSPENDED), anyString(),
                contains("3 open reports"), any());
        verify(reportService).resolveReports(OWNER);
        verify(postingRepository).cancelAllOnSaleByRestaurantId(OWNER);
    }

    @Test
    void approve_rejected_isConflict() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.REJECTED)));

        assertThatThrownBy(() -> restaurantService.approveRestaurant(OWNER))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(notificationService);
    }

    @Test
    void reject_approved_isConflict() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.APPROVED)));

        assertThatThrownBy(() -> restaurantService.rejectRestaurant(OWNER, new RestaurantStatusRequest("no")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void suspend_pending_isConflict() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.PENDING)));

        assertThatThrownBy(() -> restaurantService.suspendRestaurant(OWNER, new RestaurantStatusRequest("no")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getApprovedRestaurant_pending_isHiddenAsNotFound() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.PENDING)));

        assertThatThrownBy(() -> restaurantService.getApprovedRestaurant(OWNER)).isInstanceOf(NotFoundException.class);
    }


    /** Help function: the owner's restaurant in this status */
    private static Restaurant restaurant(Restaurant.RestaurantStatus status) {
        Restaurant restaurant = new Restaurant();
        restaurant.setId(OWNER);
        restaurant.setName("Resto");
        restaurant.setStatus(status);
        return restaurant;
    }
}
