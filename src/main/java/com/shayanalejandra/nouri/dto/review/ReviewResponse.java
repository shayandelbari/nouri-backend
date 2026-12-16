package com.shayanalejandra.nouri.dto.review;

import java.time.Instant;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.feedback.Review;

/** A review as shown on the restaurant's page. clientId stays on the server. */
public record ReviewResponse(
        String id,
        String transactionId,
        String restaurantId,
        String branchId,
        String label,
        String description,
        int score,
        Review.ReviewStatus status,
        String reply,
        Instant createdAt
) {

    public static ReviewResponse from(Review review) {
        return new ReviewResponse(
                review.getId(),
                review.getTransactionId(),
                review.getRestaurantId(),
                review.getBranchId(),
                review.getLabel(),
                review.getDescription(),
                review.getScore(),
                review.getStatus(),
                review.getReply(),
                toInstant(review.getCreatedAt()));
    }

    /** Firestore's Timestamp -> java.time.Instant (same as MeResponse). */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
