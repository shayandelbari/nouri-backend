package com.shayanalejandra.nouri.controller.restaurant;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
    @PostMapping("/me")
    public ResponseEntity<RestaurantResponse> createRestaurantProfile(@AuthenticationPrincipal Jwt token,
                                                                      @Valid @RequestBody RestaurantRequest request) {
        RestaurantResponse created = restaurantService.createRestaurantProfile(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/restaurants/me")).body(created);
    }

    /** Owner: its profile in any status (shows statusReason if rejected or suspended). */
    @GetMapping("/me")
    public RestaurantResponse getMyRestaurant(@AuthenticationPrincipal Jwt token) {
        return restaurantService.getMyRestaurant(token.getSubject());
    }

    /** Owner: replaces the editable fields. A REJECTED restaurant goes back to PENDING. */
    @PutMapping("/me")
    public RestaurantResponse updateMyRestaurant(@AuthenticationPrincipal Jwt token,
                                                 @Valid @RequestBody RestaurantRequest request) {
        return restaurantService.updateMyRestaurant(token.getSubject(), request);
    }

    /** Clients: APPROVED restaurants. */
    @GetMapping
    public List<RestaurantResponse> getApprovedRestaurants() {
        return restaurantService.getApprovedRestaurants();
    }

    /** Admin: every restaurant, in every status. */
    @GetMapping("/all")
    public List<RestaurantResponse> getAllRestaurants(@AuthenticationPrincipal Jwt token) {
        return restaurantService.getAllRestaurants(token.getSubject());
    }

    /** Clients: one APPROVED restaurant (404 otherwise). */
    @GetMapping("/{id}")
    public RestaurantResponse getRestaurant(@PathVariable String id) {
        return restaurantService.getApprovedRestaurant(id);
    }

    /** Admin: PENDING or SUSPENDED -> APPROVED. */
    @PatchMapping("/{id}/approve")
    public RestaurantResponse approveRestaurant(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return restaurantService.approveRestaurant(token.getSubject(), id);
    }

    /** Admin: PENDING -> REJECTED, with { "reason": ... }. */
    @PatchMapping("/{id}/reject")
    public RestaurantResponse rejectRestaurant(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                               @Valid @RequestBody RestaurantStatusRequest request) {
        return restaurantService.rejectRestaurant(token.getSubject(), id, request);
    }

    /** Admin: APPROVED -> SUSPENDED, with { "reason": ... }. */
    @PatchMapping("/{id}/suspend")
    public RestaurantResponse suspendRestaurant(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                                @Valid @RequestBody RestaurantStatusRequest request) {
        return restaurantService.suspendRestaurant(token.getSubject(), id, request);
    }
}
