package com.shayanalejandra.nouri.controller.catalogue;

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

import com.shayanalejandra.nouri.dto.foodCategory.FoodCategoryRequest;
import com.shayanalejandra.nouri.dto.foodCategory.FoodCategoryResponse;
import com.shayanalejandra.nouri.service.catalogue.FoodCategoryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Food categories. Anyone signed in can list the active ones; the rest is admin-only (403 otherwise).
 * No DELETE: food items keep pointing at their category, so it's deactivated instead.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/food-categories")
@RequiredArgsConstructor
public class FoodCategoryController {

    private final FoodCategoryService foodCategoryService;

    /** Active categories only: what restaurants pick from when creating a food item. */
    @GetMapping
    public List<FoodCategoryResponse> getAvailableCategories() {
        return foodCategoryService.getAvailableCategories();
    }

    /** Admin: all categories, deactivated ones included. */
    @GetMapping("/all")
    public List<FoodCategoryResponse> getAllCategories(@AuthenticationPrincipal Jwt token) {
        return foodCategoryService.getAllCategories(token.getSubject());
    }

    /** Admin: 201 Created, 409 if the name is taken (ignoring case). */
    @PostMapping
    public ResponseEntity<FoodCategoryResponse> createCategory(@AuthenticationPrincipal Jwt token,
                                                     @Valid @RequestBody FoodCategoryRequest request) {
        FoodCategoryResponse created = foodCategoryService.createCategory(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/food-categories/" + created.id())).body(created);
    }

    /** Admin: rename. 409 if another category already has the name. */
    @PutMapping("/{id}")
    public FoodCategoryResponse renameCategory(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                     @Valid @RequestBody FoodCategoryRequest request) {
        return foodCategoryService.renameCategory(token.getSubject(), id, request);
    }

    /** Admin: hide it from restaurants. 409 while a non-archived food item uses it. */
    @PatchMapping("/{id}/deactivate")
    public FoodCategoryResponse deactivateCategory(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return foodCategoryService.setCategoryActive(token.getSubject(), id, false);
    }

    /** Admin: make it available again. */
    @PatchMapping("/{id}/activate")
    public FoodCategoryResponse activateCategory(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return foodCategoryService.setCategoryActive(token.getSubject(), id, true);
    }
}
