package com.shayanalejandra.nouri.service.catalogue;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.foodCategory.FoodCategoryRequest;
import com.shayanalejandra.nouri.dto.foodCategory.FoodCategoryResponse;
import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.FoodCategoryRepository;
import com.shayanalejandra.nouri.repository.catalogue.FoodItemRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Food categories (foodCategories/{id}). Only admins add, rename and (de)activate them.
 * Every food item has exactly one, and it must be active when the item is created or edited.
 *
 * Admin methods start with userService.requireRole(adminUid, ADMIN): 403 for any other role.
 * FoodCategory's are never deleted: food items keep pointing at them, so they're deactivated instead.
 */
@Service
@RequiredArgsConstructor
public class FoodCategoryService {

    private final FoodCategoryRepository foodCategoryRepository;
    private final FoodItemRepository foodItemRepository;
    private final UserService userService;

    /** The categories a restaurant can pick from (selected by admin) */
    public List<FoodCategoryResponse> getAvailableCategories() {
        //findAll() reads the whole (small, admin-managed) collection; filter keeps only active ones
        return foodCategoryRepository.findAll().stream()
                .filter(FoodCategory::isActive)
                .map(FoodCategoryResponse::from)
                .toList();
    }

    /** Admin: all categories, deactivated ones included. */
    public List<FoodCategoryResponse> getAllCategories(String adminUid) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        return foodCategoryRepository.findAll().stream()
                .map(FoodCategoryResponse::from)
                .toList();
    }

    /** Admin: create a category without repeating names Pasta == pasta. */
    public FoodCategoryResponse createCategory(String adminUid, FoodCategoryRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        checkNameIsFree(request.name(), null);

        FoodCategory category = new FoodCategory();
        category.setName(request.name().trim());
        category.setActive(true);

        //save(): no id yet, so Firestore generates one
        return FoodCategoryResponse.from(foodCategoryRepository.save(category));
    }

    /** Admin: rename a category (checks name availability again and updates existing one) */
    public FoodCategoryResponse renameCategory(String adminUid, String categoryId, FoodCategoryRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        FoodCategory category = foodCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        checkNameIsFree(request.name(), categoryId);
        category.setName(request.name().trim());

        return FoodCategoryResponse.from(foodCategoryRepository.save(category));
    }

    /** Admin: deactivate (false) or reactivate (true). 409 when deactivating a category a food item still uses. */
    public FoodCategoryResponse setCategoryActive(String adminUid, String categoryId, boolean active) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        FoodCategory category = foodCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        //Only deactivating is restricted; reactivating is always allowed.
        //Archived items don't count: they can't be edited or posted until they're unarchived
        if (!active && foodItemRepository.existsActiveByCategoryId(categoryId)) {
            throw new ConflictException("This category is used by a food item and can't be deactivated");
        }
        category.setActive(active);

        return FoodCategoryResponse.from(foodCategoryRepository.save(category));
    }

    /** Used by FoodItemService. 404 if it doesn't exist, 409 if an admin deactivated it. */
    public FoodCategory getActiveCategory(String categoryId) {
        FoodCategory category = foodCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        if (!category.isActive()) {
            throw new ConflictException("Food category is no longer available");
        }
        return category;
    }

    /**
     * Loads many categories in one call (to build lists of food items).
     * findAllByIds uses Firestore's getAll(): one round-trip for every id. Ids with no document are left out of the Map.
     */
    public Map<String, FoodCategory> getCategoriesByIds(Collection<String> categoryIds) {
        return foodCategoryRepository.findAllByIds(categoryIds);
    }

    /** Help function: 409 if another category already has this name (ignoring case and spaces around it) */
    private void checkNameIsFree(String name, String categoryId) {
        //anyMatch: true as soon as one element passes the test (stops there).
        //The id check skips the category being renamed, so changing only its case (pasta -> Pasta) is allowed
        boolean taken = foodCategoryRepository.findAll().stream()
                .anyMatch(other -> !other.getId().equals(categoryId)
                        && other.getName().equalsIgnoreCase(name.trim()));
        //.equalsIgnoreCase is a string function that compares 2 strings
        //ignoring uppercase and lower case differences (Pasta == pasta)

        if (taken) {
            throw new ConflictException("A food category named \"" + name.trim() + "\" already exists");
        }
    }
}
