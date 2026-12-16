package com.shayanalejandra.nouri.dto.restaurantCategory;

import jakarta.validation.constraints.NotBlank;

/** Admin creates or renames a restaurant category: { "name": "Bakery" } */
public record RestaurantCategoryRequest(
        @NotBlank(message = "name is required")
        String name
) {}
