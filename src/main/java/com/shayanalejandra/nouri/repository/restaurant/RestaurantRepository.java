package com.shayanalejandra.nouri.repository.restaurant;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * restaurants/{uid}: the document id is the owner's uid (same id as users/{uid}),
 * so each RESTAURANT account has at most one restaurant and finding it is a direct findById(uid).
 */
@Repository
public class RestaurantRepository extends FirestoreRepository<Restaurant> {
    public RestaurantRepository(Firestore firestore) {
        super(firestore, "restaurants", Restaurant.class);
    }

    /** Restaurants with this status (e.g. APPROVED for the public list, PENDING for the admin). */
    public List<Restaurant> findAllByStatus(Restaurant.RestaurantStatus status) {
        //Documents -> stream -> toObject(Restaurant.class) on each -> drop nulls -> List (same pattern as PostingRepository)
        return await(collection.whereEqualTo("status", status.name()).get()).getDocuments().stream()
                .map(document -> document.toObject(Restaurant.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /** True if at least one restaurant uses this restaurant category. Used before deactivating it. limit(1): one is enough. */
    public boolean existsByCategoryId(String categoryId) {
        return !await(collection.whereEqualTo("categoryId", categoryId).limit(1).get()).isEmpty();
    }
}
