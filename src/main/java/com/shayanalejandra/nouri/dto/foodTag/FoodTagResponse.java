package com.shayanalejandra.nouri.dto.foodTag;

import com.shayanalejandra.nouri.entity.catalogue.FoodTag;

/** A food tag as the apps see it (restaurants pick from the active ones). */
public record FoodTagResponse(
        String id,
        String name,
        boolean active
) {
    public static FoodTagResponse from(FoodTag tag) {
        return new FoodTagResponse(tag.getId(), tag.getName(), tag.isActive());
    }
}
