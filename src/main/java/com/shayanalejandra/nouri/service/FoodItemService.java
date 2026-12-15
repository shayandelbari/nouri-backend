package com.shayanalejandra.nouri.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.foodItem.FoodItemRequest;
import com.shayanalejandra.nouri.dto.foodItem.FoodItemResponse;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;
import com.shayanalejandra.nouri.entity.catalogue.FoodTag;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.FoodItemRepository;
import com.shayanalejandra.nouri.repository.catalogue.FoodCategoryRepository;
import com.shayanalejandra.nouri.repository.catalogue.FoodTagRepository;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FoodItemService {

    private final FoodItemRepository foodItemRepository;
    private final FoodCategoryRepository foodCategoryRepository;
    private final FoodTagRepository foodTagRepository;
    private final PostingRepository postingRepository;

    /**
     * Creates a new footItem in firebase using FoodItemRequest
     * Fails if tags and category don't exist
     * Returns newly created FoodItem as a FoodItemResponse (DTO)
     */
    public FoodItemResponse createFoodItem(FoodItemRequest request, String restaurantId) {

        // Check that the category exists
        FoodCategory category = foodCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        //Retrieve all tags and check that they exist
        //This is using Java Streams to process the list of tag IDs.
        //And find its respective values (returns an empty arraylist if it has none)
        List<FoodTag> tags = getTags(request.tagIds());

        // Create the FoodItem entity
        FoodItem foodItem = new FoodItem();

        //Set the restaurant id from the parameters, in our app logic, restaurant id
        //would be given from logging into the restaurant/branch account.
        foodItem.setRestaurantId(restaurantId);
        foodItem.setName(request.name());
        foodItem.setDescription(request.description());
        foodItem.setRegularPrice(request.regularPrice());
        foodItem.setCategoryId(category.getId());
        foodItem.setImage(request.image());

        foodItem.setAllergens(
                request.allergens() != null ? request.allergens() : new ArrayList<>()
        );

        foodItem.setMayContain(
                request.mayContain() != null ? request.mayContain() : new ArrayList<>()
        );

        // Store only the IDs of the tags
        foodItem.setTagIds(
                tags.stream()
                        .map(FoodTag::getId)
                        .toList()
        );

        // Save the FoodItem
        FoodItem savedItem = foodItemRepository.save(foodItem);

        // Convert the entity into a response DTO
        return new FoodItemResponse(
                savedItem.getId(),
                savedItem.getRestaurantId(),
                savedItem.getName(),
                savedItem.getDescription(),
                category.getId(),
                category.getName(),
                savedItem.getTagIds(),
                tags.stream().map(FoodTag::getName).toList(),
                savedItem.getRegularPrice(),
                savedItem.isArchived(),
                savedItem.getImage(),
                savedItem.getAllergens(),
                savedItem.getMayContain()
        );
    }


    /**
     * Updates an existing foodItem return the updated foodItem as a FoodItemResponse
     * object (DTO)
     * Fails if it doesn't exist and the restaurant owning it is not the one updating it
     * Returns the updated foodItem as a FoodItemResponse
     */
    public FoodItemResponse updateFoodItem(
            String foodItemId,
            FoodItemRequest request,
            String restaurantId) {

        //Find the existing FoodItem
        FoodItem foodItem = foodItemRepository.findById(foodItemId)
                .orElseThrow(() -> new NotFoundException("Food item not found"));

        //Make sure this restaurant owns the FoodItem
        if (!foodItem.getRestaurantId().equals(restaurantId)) {
            throw new ForbiddenException("You cannot update this food item");
        }

        //Validate the category
        FoodCategory category = foodCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        // Validate all tags
        List<FoodTag> tags = getTags(request.tagIds());

        //Update the existing entity
        foodItem.setName(request.name());
        foodItem.setDescription(request.description());
        foodItem.setRegularPrice(request.regularPrice());
        foodItem.setCategoryId(category.getId());
        foodItem.setImage(request.image());

        //Same logic as getting the tags, if they're empty (optional) just return an empty ArrayList
        foodItem.setAllergens(
                request.allergens() != null ? request.allergens() : new ArrayList<>()
        );

        foodItem.setMayContain(
                request.mayContain() != null ? request.mayContain() : new ArrayList<>()
        );

        foodItem.setTagIds(
                tags.stream()
                        .map(FoodTag::getId)
                        .toList()
        );

        FoodItem updatedItem = foodItemRepository.save(foodItem);

        return new FoodItemResponse(
                updatedItem.getId(),
                updatedItem.getRestaurantId(),
                updatedItem.getName(),
                updatedItem.getDescription(),
                category.getId(),
                category.getName(),
                updatedItem.getTagIds(),
                tags.stream().map(FoodTag::getName).toList(),
                updatedItem.getRegularPrice(),
                updatedItem.isArchived(),
                updatedItem.getImage(),
                updatedItem.getAllergens(),
                updatedItem.getMayContain()
        );
    }

    /**
     * Gets all foodItems by restaurant id
     * Returns list of foodItemResponses linked to a restaurant id
     */
    public List<FoodItemResponse> getFoodItemsByResId(String restaurantId) {

        List<FoodItem> foodItems =
                foodItemRepository.findAllByRestaurantId(restaurantId);

        return toFoodItemResponses(foodItems);
    }
    public List<FoodItemResponse> getAllFoodItems() {
        List<FoodItem> foodItems =
                foodItemRepository.findAll();

        return toFoodItemResponses(foodItems);
    }


    //DELETE
    // Only items that were never posted can be deleted for real (e.g. a typo).
    // Once a posting points at an item, deleting it would leave that posting pointing at nothing,
    // so the restaurant has to archive it instead (see updateFoodItemStatus).
    public void deleteFoodItem(String foodItemId, String restaurantId) {

        // 1. Find the FoodItem
        FoodItem foodItem = foodItemRepository.findById(foodItemId)
                .orElseThrow(() -> new NotFoundException("Food item not found"));

        // 2. Check ownership
        if (!foodItem.getRestaurantId().equals(restaurantId)) {
            throw new ForbiddenException("You cannot delete this food item");
        }

        // 3. Refuse if any posting was made from it -> 409 Conflict
        if (postingRepository.existsByFoodItemId(foodItemId)) {
            throw new ConflictException(
                    "This food item has postings and can't be deleted. Archive it instead.");
        }

        // 4. Never used, safe to delete
        foodItemRepository.deleteById(foodItemId);
    }


    //UPDATE STATUS (ARCHIVED) not used in FoodItemRequest, but has a dto of its own
    public FoodItemResponse updateFoodItemStatus(
            String foodItemId,
            boolean archived,
            String restaurantId) {

        FoodItem foodItem = foodItemRepository.findById(foodItemId)
                .orElseThrow(() -> new NotFoundException("Food item not found"));

        if (!foodItem.getRestaurantId().equals(restaurantId)) {
            throw new ForbiddenException("You cannot update this food item");
        }

        FoodCategory category = foodCategoryRepository.findById(foodItem.getCategoryId())
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        List<FoodTag> tags = getTags(foodItem.getTagIds());
        foodItem.setArchived(archived);
        foodItemRepository.save(foodItem);

        return new FoodItemResponse(
                foodItem.getId(),
                foodItem.getRestaurantId(),
                foodItem.getName(),
                foodItem.getDescription(),
                category.getId(),
                category.getName(),
                foodItem.getTagIds(),
                tags.stream().map(FoodTag::getName).toList(),
                foodItem.getRegularPrice(),
                foodItem.isArchived(),
                foodItem.getImage(),
                foodItem.getAllergens(),
                foodItem.getMayContain()
        );
    }


    /**
     * Help function to get all tags fr
     */
    private List<FoodTag> getTags(List<String> tagIds) {

        if (tagIds == null || tagIds.isEmpty()){
            return new ArrayList<>();
        }

        //If it's not null/empty (as tags are optional) return the tags
        return tagIds.stream()
                .map(tagId -> foodTagRepository.findById(tagId)
                        .orElseThrow(() -> new NotFoundException(
                                "Food tag not found: " + tagId)))
                .toList();
    }


    /**
     * Reusable function to map  all foodItems to a FoodItemResponse list
     * Fails when categories/tags are not found, uses Maps based on FirebaseRepository function findAllByIds
     * Returns a list of FoodItemResponses
     */
    private List<FoodItemResponse> toFoodItemResponses(List<FoodItem> foodItems) {

        // Collect all category IDs
        List<String> categoryIds = foodItems.stream()
                .map(FoodItem::getCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Collect all tag IDs (handles null tag lists)
        List<String> tagIds = foodItems.stream()
                .filter(item -> item.getTagIds() != null)
                .flatMap(item -> item.getTagIds().stream())
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Retrieve all categories and tags in batches
        Map<String, FoodCategory> categories =
                foodCategoryRepository.findAllByIds(categoryIds);

        Map<String, FoodTag> tags =
                foodTagRepository.findAllByIds(tagIds);

        // Convert FoodItems into responses
        return foodItems.stream()
                .map(foodItem -> {

                    FoodCategory category = categories.get(foodItem.getCategoryId());

                    if (category == null) {
                        throw new NotFoundException("Food category not found");
                    }

                    List<String> itemTagIds = foodItem.getTagIds() != null
                            ? foodItem.getTagIds()
                            : new ArrayList<>();

                    List<String> tagNames = itemTagIds.stream()
                            .map(tagId -> {
                                FoodTag tag = tags.get(tagId);

                                if (tag == null) {
                                    throw new NotFoundException(
                                            "Food tag not found: " + tagId);
                                }

                                return tag.getName();
                            })
                            .toList();

                    return new FoodItemResponse(
                            foodItem.getId(),
                            foodItem.getRestaurantId(),
                            foodItem.getName(),
                            foodItem.getDescription(),
                            category.getId(),
                            category.getName(),
                            itemTagIds,
                            tagNames,
                            foodItem.getRegularPrice(),
                            foodItem.isArchived(),
                            foodItem.getImage(),
                            foodItem.getAllergens(),
                            foodItem.getMayContain()
                    );
                })
                .toList();
    }

}


