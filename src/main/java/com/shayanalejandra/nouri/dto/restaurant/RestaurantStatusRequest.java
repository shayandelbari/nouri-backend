package com.shayanalejandra.nouri.dto.restaurant;

import jakarta.validation.constraints.NotBlank;

/** Admin rejects or suspends a restaurant and says why. The restaurant sees it as statusReason. */
public record RestaurantStatusRequest(
        @NotBlank
        String reason
) {}
