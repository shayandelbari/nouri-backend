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

import com.shayanalejandra.nouri.dto.restaurantCategory.RestaurantCategoryRequest;
import com.shayanalejandra.nouri.dto.restaurantCategory.RestaurantCategoryResponse;
import com.shayanalejandra.nouri.service.restaurant.RestaurantCategoryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Restaurant categories. Anyone signed in can list the active ones; the rest is admin-only (403 otherwise).
 * No DELETE: restaurants keep pointing at their category, so it's deactivated instead.
 * Same endpoints as FoodCategoryController. See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/restaurant-categories")
@RequiredArgsConstructor
public class RestaurantCategoryController {

    private final RestaurantCategoryService restaurantCategoryService;

    /** Active categories only: what restaurants pick from for their profile. */
    @GetMapping
    public List<RestaurantCategoryResponse> getAvailableCategories() {
        return restaurantCategoryService.getAvailableCategories();
    }

    /** Admin: all categories, deactivated ones included. */
    @GetMapping("/all")
    public List<RestaurantCategoryResponse> getAllCategories(@AuthenticationPrincipal Jwt token) {
        return restaurantCategoryService.getAllCategories(token.getSubject());
    }

    /** Admin: 201 Created, 409 if the name is taken (ignoring case). */
    @PostMapping
    public ResponseEntity<RestaurantCategoryResponse> createCategory(@AuthenticationPrincipal Jwt token,
                                                                     @Valid @RequestBody RestaurantCategoryRequest request) {
        RestaurantCategoryResponse created = restaurantCategoryService.createCategory(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/restaurant-categories/" + created.id())).body(created);
    }

    /** Admin: rename. 409 if another category already has the name. */
    @PutMapping("/{id}")
    public RestaurantCategoryResponse renameCategory(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                                     @Valid @RequestBody RestaurantCategoryRequest request) {
        return restaurantCategoryService.renameCategory(token.getSubject(), id, request);
    }

    /** Admin: hide it from restaurants. 409 while a restaurant uses it. */
    @PatchMapping("/{id}/deactivate")
    public RestaurantCategoryResponse deactivateCategory(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return restaurantCategoryService.setCategoryActive(token.getSubject(), id, false);
    }

    /** Admin: make it available again. */
    @PatchMapping("/{id}/activate")
    public RestaurantCategoryResponse activateCategory(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return restaurantCategoryService.setCategoryActive(token.getSubject(), id, true);
    }
}
