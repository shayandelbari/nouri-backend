package com.shayanalejandra.nouri.dto.transaction;

import jakarta.validation.constraints.NotBlank;

/** Restaurant confirms a pickup with the code the client shows at the counter. */
public record PickupRequest(
        @NotBlank
        String pickupCode
) {}
