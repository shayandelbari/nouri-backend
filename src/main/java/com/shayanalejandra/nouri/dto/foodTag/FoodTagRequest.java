package com.shayanalejandra.nouri.dto.foodTag;

import jakarta.validation.constraints.NotBlank;

/** Admin creates or renames a food tag: { "name": "Vegan" } */
public record FoodTagRequest(
        @NotBlank(message = "name is required")
        String name
) {}
