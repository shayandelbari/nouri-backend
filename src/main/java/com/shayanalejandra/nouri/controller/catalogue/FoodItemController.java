package com.shayanalejandra.nouri.controller.catalogue;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.foodItem.FoodItemRequest;
import com.shayanalejandra.nouri.dto.foodItem.FoodItemResponse;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.security.RestaurantOnly;
import com.shayanalejandra.nouri.service.catalogue.FoodItemService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * The signed-in restaurant's menu. The restaurant id is the caller's uid from the verified token,
 * so a restaurant can only read and change its own items (403 for anyone else's). *
 * How a request reaches a method:
 *   @RestController + @RequestMapping: this class answers URLs under the base path, and return values become JSON
 *   @GetMapping/@PostMapping/@PutMapping/@PatchMapping/@DeleteMapping: which HTTP method and sub-path each method handles
 *   @PathVariable String id: the {id} part of the URL
 *   @Valid @RequestBody: JSON body -> DTO, then the DTO's validation annotations are checked (400 if one fails)
 *   @CurrentUid String uid: the caller's uid, from the verified Firebase token
 *   @RestaurantOnly (on the class here; also @ClientOnly, @AdminOnly): only that role, with a finished profile,
 *     may call it, 403 otherwise. Role and profile come from users/{uid}, read by security/UserRoleConverter
 * Errors thrown by services are turned into responses by GlobalExceptionHandler, so there's no try/catch here.
 */
@RestaurantOnly
@RestController
@RequestMapping("/api/food-items")
@RequiredArgsConstructor
public class FoodItemController {

    private final FoodItemService foodItemService;

    /** All of the caller's items, archived ones included. */
    @GetMapping
    public List<FoodItemResponse> getMyFoodItems(@CurrentUid String uid) {
        return foodItemService.getFoodItemsByResId(uid);
    }

    /** 201 Created. 403 if the caller isn't a restaurant, 404/409 for a missing/deactivated category or tag. */
    @PostMapping
    public ResponseEntity<FoodItemResponse> createFoodItem(@CurrentUid String uid,
                                                           @Valid @RequestBody FoodItemRequest request) {
        FoodItemResponse created = foodItemService.createFoodItem(request, uid);
        //ResponseEntity.created(uri): status 201 plus a Location header pointing at the new item
        return ResponseEntity.created(URI.create("/api/food-items/" + created.id())).body(created);
    }

    /** Replaces the editable fields. 409 if the item is archived. */
    @PutMapping("/{id}")
    public FoodItemResponse updateFoodItem(@CurrentUid String uid, @PathVariable String id,
                                           @Valid @RequestBody FoodItemRequest request) {
        return foodItemService.updateFoodItem(id, request, uid);
    }

    /** Hides the item from new postings. Existing postings keep their own copy of its data. */
    @PatchMapping("/{id}/archive")
    public FoodItemResponse archiveFoodItem(@CurrentUid String uid, @PathVariable String id) {
        return foodItemService.updateFoodItemStatus(id, true, uid);
    }

    /** Makes the item available for new postings again. */
    @PatchMapping("/{id}/unarchive")
    public FoodItemResponse unarchiveFoodItem(@CurrentUid String uid, @PathVariable String id) {
        return foodItemService.updateFoodItemStatus(id, false, uid);
    }

    /** 204 No Content. 409 if the item was ever posted (archive it instead). */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFoodItem(@CurrentUid String uid, @PathVariable String id) {
        foodItemService.deleteFoodItem(id, uid);
        return ResponseEntity.noContent().build(); //204: success with no body
    }
}
