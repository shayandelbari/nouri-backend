package com.shayanalejandra.nouri.dto.categoryRequest;

import com.shayanalejandra.nouri.entity.restaurant.CategoryRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Restaurant asks the admins for a category or tag that doesn't exist yet:
 * { "type": "FOOD_TAG", "proposedName": "Halal", "reason": "Most of our menu is halal" }
 */
public record NewCategoryRequest(
        @NotNull(message = "type is required")
        CategoryRequest.CategoryType type, //RESTAURANT_CATEGORY, FOOD_CATEGORY or FOOD_TAG

        @NotBlank(message = "proposedName is required")
        String proposedName,

        //Optional: why it's needed
        String reason
) {}
