package com.shayanalejandra.nouri.dto.report;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;

/** Admin: a restaurant with enough open reports to need a decision, and what the reports say. */
public record FlaggedRestaurantResponse(
        String restaurantId,
        String restaurantName,
        int reportCount,
        List<ReportSummary> reports
) {

    /** One report. Only the day, not the time: an exact time could give away who sent it. */
    public record ReportSummary(Report.ReportTypes category, String description, LocalDate reportedOn) {
    }

    public static FlaggedRestaurantResponse from(Restaurant restaurant, List<Report> reports) {
        return new FlaggedRestaurantResponse(
                restaurant.getId(),
                restaurant.getName(),
                reports.size(),
                reports.stream()
                        .map(report -> new ReportSummary(report.getCategory(), report.getDescription(),
                                toDate(report.getCreatedAt())))
                        .toList());
    }

    private static LocalDate toDate(Timestamp ts) {
        return ts == null ? null
                : LocalDate.ofInstant(Instant.ofEpochSecond(ts.getSeconds()), ZoneId.of("America/Montreal"));
    }
}
