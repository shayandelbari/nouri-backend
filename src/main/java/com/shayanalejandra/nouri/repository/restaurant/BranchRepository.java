package com.shayanalejandra.nouri.repository.restaurant;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/** The "branches" collection (auto-generated ids). Each branch points at its restaurant with restaurantId. */
@Repository
public class BranchRepository extends FirestoreRepository<Branch> {
    public BranchRepository(Firestore firestore) {
        super(firestore, "branches", Branch.class);
    }

    /** All of a restaurant's branches, in every status. */
    public List<Branch> findAllByRestaurantId(String restaurantId) {
        //Documents -> stream -> toObject(Branch.class) on each -> drop nulls -> List (same pattern as PostingRepository)
        return await(collection.whereEqualTo("restaurantId", restaurantId).get()).getDocuments().stream()
                .map(document -> document.toObject(Branch.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
