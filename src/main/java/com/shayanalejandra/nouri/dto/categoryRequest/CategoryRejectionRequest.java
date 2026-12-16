package com.shayanalejandra.nouri.dto.categoryRequest;

import jakarta.validation.constraints.NotBlank;

/** Admin rejects a request and tells the restaurant why. */
public record CategoryRejectionRequest(
        @NotBlank
        String adminNote
) {}
