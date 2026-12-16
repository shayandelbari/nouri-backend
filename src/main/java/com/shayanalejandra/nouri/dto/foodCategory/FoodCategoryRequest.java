package com.shayanalejandra.nouri.dto.foodCategory;

import jakarta.validation.constraints.NotBlank;

/** Admin creates or renames a food category: { "name": "Desserts" } */
public record FoodCategoryRequest(
        @NotBlank(message = "name is required")
        String name
) {}
