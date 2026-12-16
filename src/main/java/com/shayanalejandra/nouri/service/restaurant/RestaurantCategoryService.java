package com.shayanalejandra.nouri.service.restaurant;

import java.util.List;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.restaurantCategory.RestaurantCategoryRequest;
import com.shayanalejandra.nouri.dto.restaurantCategory.RestaurantCategoryResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.restaurant.RestaurantCategory;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantCategoryRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Restaurant categories (restaurantCategories/{id}), e.g. Bakery or Café. Same logic as FoodCategoryService:
 * only admins add, rename and (de)activate them, and every restaurant has exactly one active category.
 *
 * Admin methods start with userService.requireRole(adminUid, ADMIN): 403 for any other role.
 * They're never deleted: restaurants keep pointing at them, so they're deactivated instead.
 */
@Service
@RequiredArgsConstructor
public class RestaurantCategoryService {

    private final RestaurantCategoryRepository restaurantCategoryRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserService userService;

    /** The categories a restaurant can pick from (selected by admin) */
    public List<RestaurantCategoryResponse> getAvailableCategories() {
        //findAll() reads the whole (small, admin-managed) collection; filter keeps only active ones
        return restaurantCategoryRepository.findAll().stream()
                .filter(RestaurantCategory::isActive)
                .map(RestaurantCategoryResponse::from)
                .toList();
    }

    /** Admin: all categories, deactivated ones included. */
    public List<RestaurantCategoryResponse> getAllCategories(String adminUid) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        return restaurantCategoryRepository.findAll().stream()
                .map(RestaurantCategoryResponse::from)
                .toList();
    }

    /** Admin: create a category without repeating names (Bakery == bakery). Also used by CategoryRequestService. */
    public RestaurantCategoryResponse createCategory(String adminUid, RestaurantCategoryRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        checkNameIsFree(request.name(), null);

        RestaurantCategory category = new RestaurantCategory();
        category.setName(request.name().trim());
        category.setActive(true);

        //save(): no id yet, so Firestore generates one
        return RestaurantCategoryResponse.from(restaurantCategoryRepository.save(category));
    }

    /** Admin: rename a category (checks name availability again and updates existing one) */
    public RestaurantCategoryResponse renameCategory(String adminUid, String categoryId,
                                                     RestaurantCategoryRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        RestaurantCategory category = restaurantCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Restaurant category not found"));

        checkNameIsFree(request.name(), categoryId);
        category.setName(request.name().trim());

        return RestaurantCategoryResponse.from(restaurantCategoryRepository.save(category));
    }

    /** Admin: deactivate (false) or reactivate (true). 409 when deactivating a category a restaurant still uses. */
    public RestaurantCategoryResponse setCategoryActive(String adminUid, String categoryId, boolean active) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        RestaurantCategory category = restaurantCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Restaurant category not found"));

        //Only deactivating is restricted; reactivating is always allowed (same rule as food categories)
        if (!active && restaurantRepository.existsByCategoryId(categoryId)) {
            throw new ConflictException("This category is used by a restaurant and can't be deactivated");
        }
        category.setActive(active);

        return RestaurantCategoryResponse.from(restaurantCategoryRepository.save(category));
    }

    /** Used by RestaurantService. 404 if it doesn't exist, 409 if an admin deactivated it. */
    public RestaurantCategory getActiveCategory(String categoryId) {
        RestaurantCategory category = restaurantCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Restaurant category not found"));

        if (!category.isActive()) {
            throw new ConflictException("Restaurant category is no longer available");
        }
        return category;
    }

    /** Help function: 409 if another category already has this name (ignoring case and spaces around it) */
    private void checkNameIsFree(String name, String categoryId) {
        //anyMatch: true as soon as one element passes the test. The id check skips the category being renamed
        boolean taken = restaurantCategoryRepository.findAll().stream()
                .anyMatch(other -> !other.getId().equals(categoryId)
                        && other.getName().equalsIgnoreCase(name.trim()));

        if (taken) {
            throw new ConflictException("A restaurant category named \"" + name.trim() + "\" already exists");
        }
    }
}
