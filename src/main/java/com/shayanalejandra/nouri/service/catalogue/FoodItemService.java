package com.shayanalejandra.nouri.service.catalogue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.foodItem.FoodItemRequest;
import com.shayanalejandra.nouri.dto.foodItem.FoodItemResponse;
import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.entity.catalogue.FoodTag;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.security.Ownership;
import com.shayanalejandra.nouri.repository.catalogue.FoodItemRepository;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.service.storage.StorageService;

import lombok.RequiredArgsConstructor;

/**
 * A restaurant's menu (foodItems/{id}). restaurantId is always the caller's (user) uid
 * taken from the verified token, so a restaurant only sees and changes its own items.
 *
 * @Service registers this class as a Spring bean. @RequiredArgsConstructor (Lombok) writes the constructor
 * for the final fields below, and Spring passes in the matching beans (dependency injection).
 * Category and tag rules (must exist, must be active) live in FoodCategoryService and FoodTagService.
 */
@Service
@RequiredArgsConstructor
public class FoodItemService {

    private final FoodItemRepository foodItemRepository;
    private final PostingRepository postingRepository;
    private final FoodCategoryService foodCategoryService;
    private final FoodTagService foodTagService;
    private final StorageService storageService;

    /**
     * Creates a new foodItem in firebase using FoodItemRequest
     * Fails if the category/tags don't exist (404) or are deactivated (409)
     * Returns newly created FoodItem as a FoodItemResponse (DTO)
     */
    public FoodItemResponse createFoodItem(FoodItemRequest request, String restaurantId) {

        //Check if user that sent request is a restaurant

        //Category is required and must be active; tags are optional (empty list if none were sent)
        FoodCategory category = foodCategoryService.getActiveCategory(request.categoryId());
        List<FoodTag> tags = foodTagService.getActiveTags(request.tagIds());
        //403 if the image is another account's upload, 404 if it was never uploaded
        Image image = storageService.getOwnedImage(restaurantId, request.imagePath());

        FoodItem foodItem = new FoodItem();
        foodItem.setRestaurantId(restaurantId);
        foodItem.setName(request.name());
        foodItem.setDescription(request.description());
        foodItem.setRegularPrice(request.regularPrice());
        foodItem.setCategoryId(category.getId());
        //Only the ids are stored: map(FoodTag::getId) turns each FoodTag into its id
        foodItem.setTagIds(tags.stream().map(FoodTag::getId).toList());
        foodItem.setImage(image);
        //Allergen lists are optional in the request: null is stored as an empty list
        foodItem.setAllergens(request.allergens() != null ? request.allergens() : new ArrayList<>());
        foodItem.setMayContain(request.mayContain() != null ? request.mayContain() : new ArrayList<>());

        //save(): no id yet, so Firestore generates one; it returns the stored document (with id and timestamps)
        return FoodItemResponse.from(foodItemRepository.save(foodItem), category, tags);
    }

    /**
     * Updates an existing foodItem and returns it as a FoodItemResponse (DTO)
     * Fails if it doesn't exist (404), belongs to another restaurant (403) or is archived (409)
     */
    public FoodItemResponse updateFoodItem(String foodItemId, FoodItemRequest request, String restaurantId) {

        FoodItem foodItem = findOwnedFoodItem(foodItemId, restaurantId);

        if (foodItem.isArchived()) {
            throw new ConflictException("This food item is archived. Unarchive it before editing it.");
        }

        FoodCategory category = foodCategoryService.getActiveCategory(request.categoryId());
        List<FoodTag> tags = foodTagService.getActiveTags(request.tagIds());

        //Same path as now = image unchanged, nothing to check. A new path must be the caller's own upload
        Image oldImage = foodItem.getImage();
        boolean imageReplaced = oldImage == null || !Objects.equals(oldImage.getStoragePath(), request.imagePath());
        if (imageReplaced) {
            foodItem.setImage(storageService.getOwnedImage(restaurantId, request.imagePath()));
        }

        //Same fields as create; restaurantId and archived are never changed here
        foodItem.setName(request.name());
        foodItem.setDescription(request.description());
        foodItem.setRegularPrice(request.regularPrice());
        foodItem.setCategoryId(category.getId());
        foodItem.setTagIds(tags.stream().map(FoodTag::getId).toList());
        foodItem.setAllergens(request.allergens() != null ? request.allergens() : new ArrayList<>());
        foodItem.setMayContain(request.mayContain() != null ? request.mayContain() : new ArrayList<>());

        //save(): the item already has an id, so the existing document is replaced
        FoodItem saved = foodItemRepository.save(foodItem);

        //Only after the save: if it failed, the old image must still be there
        if (imageReplaced && oldImage != null) {
            deleteImageIfUnused(restaurantId, oldImage.getStoragePath());
        }
        return FoodItemResponse.from(saved, category, tags);
    }

    /**
     * Gets all foodItems by restaurant id
     * Returns list of foodItemResponses linked to a restaurant id
     */
    public List<FoodItemResponse> getFoodItemsByResId(String restaurantId) {
        return toFoodItemResponses(foodItemRepository.findAllByRestaurantId(restaurantId));
    }


    /**
     * Can only be deleted if NO postings are related to it and the restaurant the item
     * belongs to is performing the deletion
     */
    public void deleteFoodItem(String foodItemId, String restaurantId) {

        //404 if it doesn't exist, 403 if it's another restaurant's
        FoodItem foodItem = findOwnedFoodItem(foodItemId, restaurantId);

        //Any posting, in any status, still points at this item (orders, history) -> 409, archive instead

        if (postingRepository.existsByFoodItemId(foodItemId)) {
            throw new ConflictException(
                    "This food item has postings and can't be deleted. Archive it instead.");
        }

        foodItemRepository.deleteById(foodItemId);

        //No posting was ever made from it (checked above), so its image file isn't needed anymore
        if (foodItem.getImage() != null) {
            deleteImageIfUnused(restaurantId, foodItem.getImage().getStoragePath());
        }
    }


    /**
     * Archives (archived = true) or unarchives (false) a foodItem. Called by the /archive and /unarchive endpoints.
     * Archived = hidden from new postings but kept for history. Postings already published keep their own copy.
     * Fails if it doesn't exist (404), belongs to another restaurant (403),
     * or when archiving while a DRAFT or ACTIVE posting still uses it (409)
     */
    public FoodItemResponse updateFoodItemStatus(String foodItemId, boolean archived, String restaurantId) {

        FoodItem foodItem = findOwnedFoodItem(foodItemId, restaurantId);

        //Can't archive an item that a DRAFT or ACTIVE posting still uses (409 Conflict)
        if (archived && postingRepository.existsOpenByFoodItemId(foodItemId)) {
            throw new ConflictException(
                    "This food item has draft or active postings. Cancel them before archiving it.");
        }

        foodItem.setArchived(archived);

        //Reuses the list mapper for one item: List.of(...) wraps it, getFirst() takes it back out
        return toFoodItemResponses(List.of(foodItemRepository.save(foodItem))).getFirst();
    }


    /**
     * Used by PostingService: the foodItem a restaurant wants to post
     * Fails if it doesn't exist (404), belongs to another restaurant (403) or is archived (409)
     */
    public FoodItem getPostableFoodItem(String foodItemId, String restaurantId) {
        FoodItem foodItem = findOwnedFoodItem(foodItemId, restaurantId);

        if (foodItem.isArchived()) {
            throw new ConflictException("This food item is archived and can't be posted.");
        }
        return foodItem;
    }


    /**
     * Help function: finds the foodItem and checks that this restaurant owns it
     * Objects.equals so an item saved without restaurantId gives 403 instead of a NullPointerException
     */
    private FoodItem findOwnedFoodItem(String foodItemId, String restaurantId) {
        //findById returns an Optional: orElseThrow gives the item, or throws if there's none
        FoodItem foodItem = foodItemRepository.findById(foodItemId)
                .orElseThrow(() -> new NotFoundException("Food item not found"));

        Ownership.requireRestaurant(foodItem.getRestaurantId(), restaurantId, "food item");
        return foodItem;
    }

    /**
     * Help function: deletes an image file that was replaced or whose item was deleted, unless something still shows it.
     * Postings copy the item's image at publish (PostingService.publishPosting) and are kept for history,
     * so a file one of them uses stays. Another item may also have been given the same upload.
     */
    private void deleteImageIfUnused(String restaurantId, String imagePath) {
        if (postingRepository.existsByImagePath(imagePath) || foodItemRepository.existsByImagePath(imagePath)) {
            return;
        }
        storageService.deleteImage(restaurantId, imagePath);
    }

    /**
     * Reusable function to map all foodItems to a FoodItemResponse list
     * Loads all categories and tags in two batch calls instead of one call per item
     * Fails when a category is not found
     */
    private List<FoodItemResponse> toFoodItemResponses(List<FoodItem> foodItems) {

        //One Firestore call for every category id (map(FoodItem::getCategoryId) collects them).
        //The result is a Map: id -> category, so each item can look its category up
        Map<String, FoodCategory> categories = foodCategoryService.getCategoriesByIds(
                foodItems.stream().map(FoodItem::getCategoryId).toList());

        //flatMap: each item has a LIST of tag ids; flatMap merges all those lists into one stream of ids
        Map<String, FoodTag> tags = foodTagService.getTagsByIds(
                foodItems.stream().flatMap(item -> item.getTagIds().stream()).toList());

        return foodItems.stream()
                .map(foodItem -> {
                    FoodCategory category = categories.get(foodItem.getCategoryId());
                    if (category == null) {
                        throw new NotFoundException("Food category not found");
                    }

                    //tags::get = tagId -> tags.get(tagId): looks each of this item's tag ids up in the map
                    List<FoodTag> itemTags = foodItem.getTagIds().stream()
                            .map(tags::get)
                            .filter(Objects::nonNull)
                            .toList();

                    return FoodItemResponse.from(foodItem, category, itemTags);
                })
                .toList();
    }
}
