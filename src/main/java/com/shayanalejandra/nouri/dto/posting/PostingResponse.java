package com.shayanalejandra.nouri.dto.posting;

import java.time.Instant;
import java.util.List;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.entity.shared.Location;

/**
 * Complete posting info. The food/restaurant/branch fields are the copies made at publish,
 * so they're empty while the posting is a DRAFT.
 */
public record PostingResponse(
        String id,
        String foodItemId,
        String branchId,
        String restaurantId,

        long originalPrice,
        long price,
        int inventory,
        Integer maxPerOrder,

        Posting.PostingStatus status,
        Instant publishedAt,
        Instant expiryDate,

        String foodName,
        String foodDescription,
        String restaurantName,
        String branchName,
        String categoryId,
        List<String> tagIds,
        List<Allergen> allergens,
        List<Allergen> mayContain,
        Image image,
        Location location
) {

    public static PostingResponse from(Posting posting) {
        return new PostingResponse(
                posting.getId(),
                posting.getFoodItemId(),
                posting.getBranchId(),
                posting.getRestaurantId(),
                posting.getOriginalPrice(),
                posting.getPrice(),
                posting.getInventory(),
                posting.getMaxPerOrder(),
                posting.getStatus(),
                toInstant(posting.getPublishedAt()),
                toInstant(posting.getExpiryDate()),
                posting.getFoodName(),
                posting.getFoodDescription(),
                posting.getRestaurantName(),
                posting.getBranchName(),
                posting.getCategoryId(),
                posting.getTagIds(),
                posting.getAllergens(),
                posting.getMayContain(),
                posting.getImage(),
                posting.getLocation());
    }

    /** Firestore's Timestamp -> java.time.Instant (same as MeResponse). */
    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
