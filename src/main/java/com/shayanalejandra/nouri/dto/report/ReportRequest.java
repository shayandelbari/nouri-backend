package com.shayanalejandra.nouri.dto.report;

import com.shayanalejandra.nouri.entity.feedback.Report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Client reports a problem with a picked-up order (same rule as ReviewRequest).
 * The order id is only used to check it and find its branch: it isn't stored, it would identify the client.
 */
public record ReportRequest(
        @NotBlank
        String transactionId,

        @NotNull(message = "category is required")
        Report.ReportTypes category,

        @NotBlank
        String description
) {}
