package com.shayanalejandra.nouri.dto.report;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;

/**
 * Admin: one report, in the list of every report. Deidentified like FlaggedRestaurantResponse: no id (it's a
 * fingerprint of the client and the order), nothing about who sent it, and only the day, not the time.
 * restaurantName is null if the restaurant doesn't exist anymore.
 */
public record ReportResponse(
        String restaurantId,
        String restaurantName,
        String branchId,
        Report.ReportTypes category,
        String description,
        Report.ReportStatus status,
        LocalDate reportedOn
) {

    public static ReportResponse from(Report report, Restaurant restaurant) {
        return new ReportResponse(
                report.getRestaurantId(),
                restaurant == null ? null : restaurant.getName(),
                report.getBranchId(),
                report.getCategory(),
                report.getDescription(),
                report.getStatus(),
                toDate(report.getCreatedAt()));
    }

    /** Same as FlaggedRestaurantResponse: the day in Montreal. */
    private static LocalDate toDate(Timestamp ts) {
        return ts == null ? null
                : LocalDate.ofInstant(Instant.ofEpochSecond(ts.getSeconds()), ZoneId.of("America/Montreal"));
    }
}
