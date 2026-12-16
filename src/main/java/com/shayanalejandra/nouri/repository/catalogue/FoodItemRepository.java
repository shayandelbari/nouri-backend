package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Objects;

/**
 * The "foodItems" collection. Basic reads/writes are inherited from FirestoreRepository;
 * this class only adds the queries the services need.
 *
 * How a query reads:
 *   collection.whereEqualTo(...)  -> builds a Firestore Query (nothing is sent yet)
 *   .limit(n)                     -> stop after n matching documents
 *   .get()                        -> sends the query, returns an ApiFuture<QuerySnapshot> (a result that arrives later)
 *   await(...)                    -> FirestoreRepository helper: waits for it and turns errors into FirestoreAccessException
 */
@Repository
public class FoodItemRepository extends FirestoreRepository<FoodItem> {
    public FoodItemRepository(Firestore firestore){
        super(firestore, "foodItems", FoodItem.class);
    }

    /** Function to get all FoodItems based on a restaurant ID. */
    public List<FoodItem> findAllByRestaurantId(String restaurantId) {

        QuerySnapshot snapshot = await(
                collection.whereEqualTo("restaurantId", restaurantId).get()
        );

        //getDocuments(): the matching documents; toObject(): Firestore maps each one onto a FoodItem
        //(no-arg constructor + setters, and @DocumentId fills the id)
        return snapshot.getDocuments().stream()
                .map(document -> document.toObject(FoodItem.class))
                .filter(Objects::nonNull) //short og item -> item != null
                .toList();
    }

    /**
     * True if a food item (archived or not) uses this image file. Used before deleting a replaced image.
     * "image.storagePath" reads a field inside the image map (same query as PostingRepository.existsByImagePath).
     */
    public boolean existsByImagePath(String imagePath) {
        return !await(collection.whereEqualTo("image.storagePath", imagePath).limit(1).get()).isEmpty();
    }

    /** True if a non-archived food item uses this category. Answers the question if at
     * least one food item that ISN'T archived uses the category
     * Stops (limit(1)) at first match, we just need to know it exist, not how many*/
    public boolean existsActiveByCategoryId(String categoryId) {
        //2 whereEqualTo chained together immitates an AND statement. So, where
        //the id is equal to category id given and food item IS NOT archived
        return !await(collection.whereEqualTo("categoryId", categoryId)
                .whereEqualTo("archived", false).limit(1).get()).isEmpty();
        //isEmpty is true if the snapshot has no documents
    }

    /**
     * True if a non-archived food item has this tag.
     * whereArrayContains("tagIds", tagId): matches items whose tagIds list contains tagId.
     * array-contains + another filter needs a composite index: the first failing run prints a link that creates it.
     */
    public boolean existsActiveByTagId(String tagId) {
        //Same logic as existsActiveByCategoryId
        return !await(collection.whereArrayContains("tagIds", tagId)
                .whereEqualTo("archived", false).limit(1).get()).isEmpty();
    }
}
