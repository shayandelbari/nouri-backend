package com.shayanalejandra.nouri.dto.transaction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Restaurant cancels an order (e.g. the food is gone) and tells the client why. */
public record CancelRequest(
        @NotBlank
        @Size(max = 500)
        String reason
) {}
