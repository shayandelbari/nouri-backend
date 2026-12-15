package com.shayanalejandra.nouri.dto.foodItem;

import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Image;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * Food Item requests uses Jakarta Bean Validation annotations
 * validations to handle blanks and nulls and even numbers > 0 upon
 * request of creation
 * **/
public record FoodItemRequest(
        @NotBlank
        String name,

        String description,

        @NotNull(message = "price is required")
        @Positive
        Long regularPrice,

        @NotBlank
        String categoryId,

        //Tags are optional, nulls are handled in service
        List<@NotBlank String> tagIds,

        Image image,
        List<Allergen> allergens,
        List<Allergen> mayContain
) {}
