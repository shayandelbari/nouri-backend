package com.shayanalejandra.nouri.dto.foodCategory;

import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;

/** A food category as the apps see it (restaurants pick from the active ones). */
public record FoodCategoryResponse(
        String id,
        String name,
        boolean active
) {
    public static FoodCategoryResponse from(FoodCategory category) {
        return new FoodCategoryResponse(category.getId(), category.getName(), category.isActive());
    }
}
