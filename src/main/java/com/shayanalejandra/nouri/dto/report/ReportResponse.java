package com.shayanalejandra.nouri.dto.report;

import java.time.Instant;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.feedback.Report;

/** A report and, once it's closed, the admin's note. resolvedByUid stays on the server. */
public record ReportResponse(
        String id,
        String clientId,
        String restaurantId,
        String transactionId,
        Report.ReportTypes category,
        String description,
        Report.ReportStatus status,
        String resolutionNote,
        Instant createdAt
) {


    public static ReportResponse from(Report report) {
        return new ReportResponse(
                report.getId(),
                report.getClientId(),
                report.getRestaurantId(),
                report.getTransactionId(),
                report.getCategory(),
                report.getDescription(),
                report.getStatus(),
                report.getResolutionNote(),
                toInstant(report.getCreatedAt()));
    }

    /** Firestore's Timestamp -> java.time.Instant (same as MeResponse). */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
