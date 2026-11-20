package com.shayanalejandra.nouri.dto.foodItem;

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

        Image image,
        List<Allergen> allergens,
        List<Allergen> mayContain
) {
}
