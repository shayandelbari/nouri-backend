package com.shayanalejandra.nouri.dto.restaurantCategory;

import com.shayanalejandra.nouri.entity.restaurant.RestaurantCategory;

/** A restaurant category as the apps see it (restaurants pick from the active ones). */
public record RestaurantCategoryResponse(
        String id,
        String name,
        boolean active
) {
    public static RestaurantCategoryResponse from(RestaurantCategory category) {
        return new RestaurantCategoryResponse(category.getId(), category.getName(), category.isActive());
    }
}
