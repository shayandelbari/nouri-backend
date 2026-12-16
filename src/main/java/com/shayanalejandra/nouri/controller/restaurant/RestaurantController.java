package com.shayanalejandra.nouri.controller.restaurant;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.restaurant.RestaurantRequest;
import com.shayanalejandra.nouri.dto.restaurant.RestaurantResponse;
import com.shayanalejandra.nouri.dto.restaurant.RestaurantStatusRequest;
import com.shayanalejandra.nouri.security.AdminOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.security.RestaurantOnboarding;
import com.shayanalejandra.nouri.security.RestaurantOnly;
import com.shayanalejandra.nouri.service.restaurant.RestaurantService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Restaurants. "me" = the owner's own profile (uid from the verified token, like /api/clients/me);
 * clients only see APPROVED restaurants; admins see all of them and decide their status.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/restaurants")
@RequiredArgsConstructor
public class RestaurantController {

    private final RestaurantService restaurantService;

    /** Owner: 201 Created, as PENDING. 403 if not a RESTAURANT account, 409 if it already exists. */
    @RestaurantOnboarding
    @PostMapping("/me")
    public ResponseEntity<RestaurantResponse> createRestaurantProfile(@CurrentUid String uid,
                                                                      @Valid @RequestBody RestaurantRequest request) {
        RestaurantResponse created = restaurantService.createRestaurantProfile(uid, request);
        return ResponseEntity.created(URI.create("/api/restaurants/me")).body(created);
    }

    /** Owner: its profile in any status (shows statusReason if rejected or suspended). */
    @RestaurantOnboarding
    @GetMapping("/me")
    public RestaurantResponse getMyRestaurant(@CurrentUid String uid) {
        return restaurantService.getMyRestaurant(uid);
    }

    /** Owner: replaces the editable fields. A REJECTED restaurant goes back to PENDING. */
    @RestaurantOnly
    @PutMapping("/me")
    public RestaurantResponse updateMyRestaurant(@CurrentUid String uid,
                                                 @Valid @RequestBody RestaurantRequest request) {
        return restaurantService.updateMyRestaurant(uid, request);
    }

    /** Clients: APPROVED restaurants. */
    @GetMapping
    public List<RestaurantResponse> getApprovedRestaurants() {
        return restaurantService.getApprovedRestaurants();
    }

    /** Admin: every restaurant, in every status. */
    @AdminOnly
    @GetMapping("/all")
    public List<RestaurantResponse> getAllRestaurants() {
        return restaurantService.getAllRestaurants();
    }

    /** Clients: one APPROVED restaurant (404 otherwise). */
    @GetMapping("/{id}")
    public RestaurantResponse getRestaurant(@PathVariable String id) {
        return restaurantService.getApprovedRestaurant(id);
    }

    /** Admin: PENDING or SUSPENDED -> APPROVED. */
    @AdminOnly
    @PatchMapping("/{id}/approve")
    public RestaurantResponse approveRestaurant(@PathVariable String id) {
        return restaurantService.approveRestaurant(id);
    }

    /** Admin: PENDING -> REJECTED, with { "reason": ... }. */
    @AdminOnly
    @PatchMapping("/{id}/reject")
    public RestaurantResponse rejectRestaurant(@PathVariable String id,
                                               @Valid @RequestBody RestaurantStatusRequest request) {
        return restaurantService.rejectRestaurant(id, request);
    }

    /** Admin: APPROVED -> SUSPENDED, with { "reason": ... }. */
    @AdminOnly
    @PatchMapping("/{id}/suspend")
    public RestaurantResponse suspendRestaurant(@PathVariable String id,
                                                @Valid @RequestBody RestaurantStatusRequest request) {
        return restaurantService.suspendRestaurant(id, request);
    }
}
