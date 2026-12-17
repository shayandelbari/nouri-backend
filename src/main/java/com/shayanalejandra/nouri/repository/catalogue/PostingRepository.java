package com.shayanalejandra.nouri.repository.catalogue;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * The "postings" collection. Basic reads/writes are inherited from FirestoreRepository;
 * this class only adds the queries the services need (same query pattern as FoodItemRepository).
 * Enums are stored as their name in Firestore, so status filters compare with status.name() ("ACTIVE").
 */
@Repository
public class PostingRepository extends FirestoreRepository<Posting> {
    public PostingRepository(Firestore firestore){
        super(firestore, "postings", Posting.class);
    }

    /**
     * True if at least one posting (in any status) was made from this food item.
     * Used before deleting a food item. limit(1): one match is enough to answer.
     */
    public boolean existsByFoodItemId(String foodItemId) {
        return !await(
                collection.whereEqualTo("foodItemId", foodItemId).limit(1).get()
        ).isEmpty();
    }

    /**
     * True if a posting (in any status) shows this image file. Used before deleting a replaced food item image:
     * postings keep the image they were published with. "image.storagePath" reads a field inside the image map.
     */
    public boolean existsByImagePath(String imagePath) {
        return !await(
                collection.whereEqualTo("image.storagePath", imagePath).limit(1).get()
        ).isEmpty();
    }

    /**
     * True if a DRAFT or ACTIVE posting was made from this food item. Used before archiving a food item.
     * whereIn("status", [...]): matches documents whose status is any of the listed values (like SQL IN).
     */
    public boolean existsOpenByFoodItemId(String foodItemId) {
        return !await(collection.whereEqualTo("foodItemId", foodItemId)
                .whereIn("status", List.of(Posting.PostingStatus.DRAFT.name(), Posting.PostingStatus.ACTIVE.name()))
                .limit(1).get()).isEmpty();
    }

    /**
     * True if a DRAFT or ACTIVE posting is at this branch. Used before closing a branch
     * (same query as existsOpenByFoodItemId, on branchId).
     */
    public boolean existsOpenByBranchId(String branchId) {
        return !await(collection.whereEqualTo("branchId", branchId)
                .whereIn("status", List.of(Posting.PostingStatus.DRAFT.name(), Posting.PostingStatus.ACTIVE.name()))
                .limit(1).get()).isEmpty();
    }

    /** Find all of a restaurant's postings, in every status. */
    public List<Posting> findAllByRestaurantId(String restaurantId) {
        //Documents -> stream -> toObject(Posting.class) on each -> drop nulls -> List
        return await(collection.whereEqualTo("restaurantId", restaurantId).get()).getDocuments().stream()
                .map(document -> document.toObject(Posting.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * Every posting with this status, across all branches (e.g. ACTIVE for the client's home feed).
     * One whereEqualTo on a single field, so Firestore's automatic index covers it (no composite index needed).
     */
    public List<Posting> findAllByStatus(Posting.PostingStatus status) {
        return await(collection.whereEqualTo("status", status.name()).get()).getDocuments().stream()
                .map(document -> document.toObject(Posting.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /** A branch's postings with this status (e.g. ACTIVE for the client's list). Two whereEqualTo = AND. */
    public List<Posting> findAllByBranchIdAndStatus(String branchId, Posting.PostingStatus status) {
        return await(collection.whereEqualTo("branchId", branchId)
                .whereEqualTo("status", status.name()).get()).getDocuments().stream()
                .map(document -> document.toObject(Posting.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
