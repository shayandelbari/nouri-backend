package com.shayanalejandra.nouri.dto.report;

import com.shayanalejandra.nouri.entity.feedback.Report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Client reports a problem with a restaurant, optionally about one of its orders. */
public record ReportRequest(
        @NotBlank
        String restaurantId,

        //Optional: the order the report is about. Must be the client's and from this restaurant
        String transactionId,

        @NotNull(message = "category is required")
        Report.ReportTypes category,

        @NotBlank
        String description
) {}
