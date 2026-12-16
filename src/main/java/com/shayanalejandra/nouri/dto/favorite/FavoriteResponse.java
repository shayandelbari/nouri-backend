package com.shayanalejandra.nouri.dto.favorite;

import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.entity.restaurant.Branch;

/**
 * One of the client's favorite branches. The names come from the branch document
 * (null if that branch no longer exists). There's no request DTO: the branch id is in the URL.
 */
public record FavoriteResponse(
        String branchId,
        String restaurantId,
        String branchName,
        String restaurantName
) {
    /** branch may be null (not found): the names are then null. */
    public static FavoriteResponse from(Favorite favorite, Branch branch) {
        return new FavoriteResponse(
                favorite.getBranchId(),
                favorite.getRestaurantId(),
                branch != null ? branch.getName() : null,
                branch != null ? branch.getRestaurantName() : null);
    }
}
