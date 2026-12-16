package com.shayanalejandra.nouri.repository.restaurant;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.restaurant.CategoryRequest;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/** The "categoryRequests" collection (auto-generated ids). Admins list them all with the inherited findAll(). */
@Repository
public class CategoryRequestRepository extends FirestoreRepository<CategoryRequest> {
    public CategoryRequestRepository(Firestore firestore) {
        super(firestore, "categoryRequests", CategoryRequest.class);
    }

    /** The requests a restaurant has sent. */
    public List<CategoryRequest> findAllByRestaurantId(String restaurantId) {
        //Documents -> stream -> toObject(CategoryRequest.class) on each -> drop nulls -> List (same pattern as PostingRepository)
        return await(collection.whereEqualTo("restaurantId", restaurantId).get()).getDocuments().stream()
                .map(document -> document.toObject(CategoryRequest.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
