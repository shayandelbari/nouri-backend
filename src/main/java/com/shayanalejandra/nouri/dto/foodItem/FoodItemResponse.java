package com.shayanalejandra.nouri.dto.foodItem;

import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.entity.catalogue.FoodTag;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Image;

import java.util.List;

/**
 * Complete foodItem info is returned after creation**/
public record FoodItemResponse(
        String id,
        String restaurantId,
        String name,
        String description,

        String categoryId,
        String categoryName,

        List<String> tagIds,
        List<String> tagNames,

        long regularPrice,
        boolean archived,

        Image image, //storagePath + url to show it. null only for items created before images were required
        List<Allergen> allergens,
        List<Allergen> mayContain
) {

    /** Builds the response from the item and its already-loaded category and tags. */
    public static FoodItemResponse from(FoodItem item, FoodCategory category, List<FoodTag> tags) {
        return new FoodItemResponse(
                item.getId(),
                item.getRestaurantId(),
                item.getName(),
                item.getDescription(),
                category.getId(),
                category.getName(),
                tags.stream().map(FoodTag::getId).toList(),
                tags.stream().map(FoodTag::getName).toList(),
                item.getRegularPrice(),
                item.isArchived(),
                item.getImage(),
                item.getAllergens(),
                item.getMayContain()
        );
    }
}
