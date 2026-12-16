package com.shayanalejandra.nouri.dto.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Client reviews a picked-up order.
 * restaurantId and branchId aren't sent: they're copied from the transaction.
 */
public record ReviewRequest(
        @NotBlank
        String transactionId, //also the review's document id (one review per transaction)

        @NotBlank
        String label,

        //Optional
        String description,

        @NotNull(message = "score is required")
        @Min(1)
        @Max(5)
        Integer score
) {}
