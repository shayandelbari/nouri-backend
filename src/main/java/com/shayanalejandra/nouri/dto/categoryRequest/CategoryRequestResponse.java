package com.shayanalejandra.nouri.dto.categoryRequest;

import java.time.Instant;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.restaurant.CategoryRequest;
import com.shayanalejandra.nouri.entity.shared.RequestStatus;

/**
 * A category request and, once reviewed, the admin's answer.
 * resultId = id of the category/tag created on approval. reviewedByUid stays on the server.
 */
public record CategoryRequestResponse(
        String id,
        String restaurantId,
        CategoryRequest.CategoryType type,
        String proposedName,
        String reason,
        RequestStatus status,
        String finalName,
        String adminNote,
        String resultId,
        Instant createdAt
) {
    public static CategoryRequestResponse from(CategoryRequest request) {
        return new CategoryRequestResponse(
                request.getId(),
                request.getRestaurantId(),
                request.getType(),
                request.getProposedName(),
                request.getReason(),
                request.getStatus(),
                request.getFinalName(),
                request.getAdminNote(),
                request.getResultId(),
                toInstant(request.getCreatedAt()));
    }

    /** Firestore's Timestamp -> java.time.Instant (same as MeResponse). */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
