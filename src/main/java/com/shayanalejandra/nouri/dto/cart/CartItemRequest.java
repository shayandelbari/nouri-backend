package com.shayanalejandra.nouri.dto.cart;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Client adds a posting to a cart, or changes how many it wants.
 * branchId isn't sent: it's read from the posting, which decides which cart the item goes in.
 */
public record CartItemRequest(
        @NotBlank
        String postingId,

        @NotNull(message = "quantity is required")
        @Positive
        Integer quantity
) {}
