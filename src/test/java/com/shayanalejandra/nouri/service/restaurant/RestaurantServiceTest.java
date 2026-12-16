package com.shayanalejandra.nouri.service.restaurant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.restaurant.RestaurantRequest;
import com.shayanalejandra.nouri.dto.restaurant.RestaurantStatusRequest;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/** Unit tests for restaurant profiles and their admin lifecycle (PENDING -> APPROVED/REJECTED, APPROVED <-> SUSPENDED). */
@ExtendWith(MockitoExtension.class)
class RestaurantServiceTest {

    private static final String OWNER = "restaurant-1";
    private static final String ADMIN = "admin-1";

    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private RestaurantCategoryService restaurantCategoryService;
    @Mock
    private UserService userService;

    @InjectMocks
    private RestaurantService restaurantService;

    // -- profile --

    @Test
    void createRestaurantProfile_checksRoleOnly_andTwiceIsConflict() {
        when(restaurantRepository.create(eq(OWNER), any(Restaurant.class)))
                .thenThrow(new DocumentAlreadyExistsException("restaurants/restaurant-1 already exists", null));

        assertThatThrownBy(() -> restaurantService.createRestaurantProfile(OWNER,
                new RestaurantRequest("Resto", null, null, "cat-1")))
                .isInstanceOf(ConflictException.class);
        verify(userService).requireRole(OWNER, User.UserRole.RESTAURANT);
        verify(userService, never()).requireProfile(anyString(), any());
    }

    @Test
    void updateMyRestaurant_rejected_goesBackToPending_andRenamesBranches() {
        Restaurant restaurant = restaurant(Restaurant.RestaurantStatus.REJECTED);
        restaurant.setStatusReason("Missing phone");
        Branch branch = new Branch();
        when(restaurantRepository.findById(OWNER)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(branchRepository.findAllByRestaurantId(OWNER)).thenReturn(List.of(branch));

        restaurantService.updateMyRestaurant(OWNER, new RestaurantRequest("  New name ", "555", null, "cat-1"));

        assertThat(restaurant.getStatus()).isEqualTo(Restaurant.RestaurantStatus.PENDING);
        assertThat(restaurant.getStatusReason()).isNull();
        assertThat(branch.getRestaurantName()).isEqualTo("New name"); //trimmed and copied into the branch
        verify(branchRepository).save(branch);
    }

    // -- admin lifecycle --

    @Test
    void approve_pending_becomesApproved() {
        Restaurant restaurant = restaurant(Restaurant.RestaurantStatus.PENDING);
        when(restaurantRepository.findById(OWNER)).thenReturn(Optional.of(restaurant));
        when(restaurantRepository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(restaurantService.approveRestaurant(ADMIN, OWNER).status())
                .isEqualTo(Restaurant.RestaurantStatus.APPROVED);
        verify(userService).requireRole(ADMIN, User.UserRole.ADMIN);
    }

    @Test
    void approve_rejected_isConflict() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.REJECTED)));

        assertThatThrownBy(() -> restaurantService.approveRestaurant(ADMIN, OWNER))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void reject_approved_isConflict() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.APPROVED)));

        assertThatThrownBy(() -> restaurantService.rejectRestaurant(ADMIN, OWNER, new RestaurantStatusRequest("no")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void suspend_pending_isConflict() {
        when(restaurantRepository.findById(OWNER))
                .thenReturn(Optional.of(restaurant(Restaurant.RestaurantStatus.PENDING)));

        assertThatThrownBy(() -> restaurantService.suspendRestaurant(ADMIN, OWNER, new RestaurantStatusRequest("no")))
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
