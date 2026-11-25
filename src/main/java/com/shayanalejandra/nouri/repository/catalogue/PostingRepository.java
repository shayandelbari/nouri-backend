package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class PostingRepository extends FirestoreRepository<Posting> {
    public PostingRepository(Firestore firestore){
        super(firestore, "postings", Posting.class);
    }

    /** True if at least one posting (in any status) was made from this food item. */
    public boolean existsByFoodItemId(String foodItemId) {
        return !await(
                collection.whereEqualTo("foodItemId", foodItemId).limit(1).get()
        ).isEmpty();
    }
}
