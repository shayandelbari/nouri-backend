package com.shayanalejandra.nouri.dto.posting;

import java.time.Instant;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Restaurant creates or edits a draft posting: which food item, at which branch, how many and until when.
 * originalPrice isn't sent: it's copied from the food item's regularPrice.
 */
public record PostingRequest(
        @NotBlank
        String foodItemId,

        @NotBlank
        String branchId,

        @NotNull(message = "price is required")
        @Positive
        Long price, //cents, must be lower than the food item's regular price

        @NotNull(message = "inventory is required")
        @Positive
        Integer inventory,

        //Optional, null = no limit
        @Positive
        Integer maxPerOrder,

        @NotNull(message = "expiryDate is required")
        @Future
        Instant expiryDate //end of the pickup window
) {}
