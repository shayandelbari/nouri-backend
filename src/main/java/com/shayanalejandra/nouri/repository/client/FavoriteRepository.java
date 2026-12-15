package com.shayanalejandra.nouri.repository.client;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * favorites/{clientId}_{branchId}. Add one with create(idFor(clientId, branchId), favorite):
 * a second favorite for the same branch fails with DocumentAlreadyExistsException.
 */
@Repository
public class FavoriteRepository extends FirestoreRepository<Favorite> {
    public FavoriteRepository(Firestore fireStore){
        super(fireStore, "favorites", Favorite.class);
    }

    /** Document id for one client's favorite of one branch. */
    public static String idFor(String clientId, String branchId) {
        return clientId + "_" + branchId;
    }

    /** The client's favorites list. */
    public List<Favorite> findAllByClientId(String clientId) {
        return findAllWhere("clientId", clientId);
    }

    /** Everyone who favorited a branch, e.g. to notify them when it posts food. */
    public List<Favorite> findAllByBranchId(String branchId) {
        return findAllWhere("branchId", branchId);
    }

    /** Help function: one whereEqualTo query, documents -> toObject(Favorite.class) -> List (same pattern as FoodItemRepository) */
    private List<Favorite> findAllWhere(String field, String value) {
        return await(collection.whereEqualTo(field, value).get()).getDocuments().stream()
                .map(document -> document.toObject(Favorite.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
