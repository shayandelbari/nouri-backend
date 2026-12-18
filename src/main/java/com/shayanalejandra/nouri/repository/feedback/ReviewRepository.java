package com.shayanalejandra.nouri.repository.feedback;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.feedback.Review;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * reviews/{transactionId}. Add one with create(transactionId, review):
 * a second review for the same transaction fails with DocumentAlreadyExistsException.
 */
@Repository
public class ReviewRepository extends FirestoreRepository<Review> {
    public ReviewRepository(Firestore fireStore){
        super(fireStore, "reviews", Review.class);
    }

    /** A restaurant's reviews with this status (e.g. VISIBLE for the public list). Two whereEqualTo = AND. */
    public List<Review> findAllByRestaurantIdAndStatus(String restaurantId, Review.ReviewStatus status) {
        //Documents -> stream -> toObject(Review.class) on each -> drop nulls -> List (same pattern as PostingRepository)
        return await(collection.whereEqualTo("restaurantId", restaurantId)
                .whereEqualTo("status", status.name()).get()).getDocuments().stream()
                .map(document -> document.toObject(Review.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /** A restaurant's reviews in every status (admins also see the HIDDEN ones). */
    public List<Review> findAllByRestaurantId(String restaurantId) {
        return await(collection.whereEqualTo("restaurantId", restaurantId).get()).getDocuments().stream()
                .map(document -> document.toObject(Review.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /** A client's reviews, in any status (so the app knows which orders it already reviewed). */
    public List<Review> findAllByClientId(String clientId) {
        return await(collection.whereEqualTo("clientId", clientId).get()).getDocuments().stream()
                .map(document -> document.toObject(Review.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
