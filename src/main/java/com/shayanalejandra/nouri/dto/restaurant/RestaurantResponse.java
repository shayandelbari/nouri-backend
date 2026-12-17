package com.shayanalejandra.nouri.dto.restaurant;

import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.entity.shared.Image;

/** A restaurant's profile. statusReason explains a rejection or suspension (null otherwise). */
public record RestaurantResponse(
        String id,
        String name,
        String phone,
        Image logo, //storagePath + url to show it. null only for profiles created before logos were required
        String categoryId,
        Restaurant.RestaurantStatus status,
        String statusReason
) {
    public static RestaurantResponse from(Restaurant restaurant) {
        return new RestaurantResponse(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getPhone(),
                restaurant.getLogo(),
                restaurant.getCategoryId(),
                restaurant.getStatus(),
                restaurant.getStatusReason());
    }
}
