package com.shayanalejandra.nouri.dto.report;

import com.shayanalejandra.nouri.entity.feedback.Report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Client reports a problem with a restaurant. No order id: it would identify the client. */
public record ReportRequest(
        @NotBlank
        String restaurantId,

        @NotNull(message = "category is required")
        Report.ReportTypes category,

        @NotBlank
        String description
) {}
