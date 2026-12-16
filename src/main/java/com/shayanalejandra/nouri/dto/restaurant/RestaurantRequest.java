package com.shayanalejandra.nouri.dto.restaurant;

import com.shayanalejandra.nouri.entity.shared.Image;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of the restaurant's create/update profile calls.
 * No id or status: the id is the owner's uid (from the token) and only admins change the status.
 */
public record RestaurantRequest(
        @NotBlank(message = "name is required")
        String name,

        String phone,

        //Optional: logo (Firebase Storage path)
        Image image,

        //Must be an active restaurant category (GET /api/restaurant-categories)
        @NotBlank(message = "categoryId is required")
        String categoryId
) {}
