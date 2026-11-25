package com.shayanalejandra.nouri.service;

import java.util.ArrayList;
import java.util.List;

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

    //CREATE
    public FoodItemResponse createFoodItem(FoodItemRequest request, String restaurantId) {

        // Check that the category exists
        FoodCategory category = foodCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        // Retrieve all tags and check that they exist
        //This is using Java Streams to process the list of tag IDs.
        //And find its respective values and p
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


    //UPDATE
    public FoodItemResponse updateFoodItem(
            String foodItemId,
            FoodItemRequest request,
            String restaurantId) {

        // 1. Find the existing FoodItem
        FoodItem foodItem = foodItemRepository.findById(foodItemId)
                .orElseThrow(() -> new NotFoundException("Food item not found"));

        // 2. Make sure this restaurant owns the FoodItem
        if (!foodItem.getRestaurantId().equals(restaurantId)) {
            throw new ForbiddenException("You cannot update this food item");
        }

        // 3. Validate the category
        FoodCategory category = foodCategoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new NotFoundException("Food category not found"));

        // 4. Validate all tags
        List<FoodTag> tags = getTags(request.tagIds());

        // 5. Update the existing entity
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

        foodItem.setTagIds(
                tags.stream()
                        .map(FoodTag::getId)
                        .toList()
        );

        // 6. Save the updated entity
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

    //GET ALL BY RESTAURANT ID
    public List<FoodItemResponse> getAllFoodItems(String restaurantId) {

        List<FoodItem> foodItems =
                foodItemRepository.findAllByRestaurantId(restaurantId);

        return foodItems.stream()
                .map(foodItem -> {

                    FoodCategory category = foodCategoryRepository.findById(foodItem.getCategoryId())
                            .orElseThrow(() -> new NotFoundException("Food category not found"));

                    List<FoodTag> tags = getTags(foodItem.getTagIds());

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
                })
                .toList();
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
    public FoodItem updateFoodItemStatus(
            String foodItemId,
            boolean archived,
            String restaurantId) {

        FoodItem foodItem = foodItemRepository.findById(foodItemId)
                .orElseThrow(() -> new NotFoundException("Food item not found"));

        if (!foodItem.getRestaurantId().equals(restaurantId)) {
            throw new ForbiddenException("You cannot update this food item");
        }

        foodItem.setArchived(archived);

        return foodItemRepository.save(foodItem);
    }


    //Helper function to check if the tags given exist
    private List<FoodTag> getTags(List<String> tagIds) {

        return tagIds.stream()
                .map(tagId -> foodTagRepository.findById(tagId)
                        .orElseThrow(() -> new NotFoundException(
                                "Food tag not found: " + tagId)))
                .toList();
    }

}