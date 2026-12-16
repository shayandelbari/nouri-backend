package com.shayanalejandra.nouri.dto.review;

import jakarta.validation.constraints.NotBlank;

/** Restaurant answers a review. Sending it again replaces the previous reply. */
public record ReviewReplyRequest(
        @NotBlank
        String reply
) {}
