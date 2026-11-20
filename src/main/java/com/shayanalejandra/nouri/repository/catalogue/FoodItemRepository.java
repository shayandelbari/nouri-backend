package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Objects;

@Repository
public class FoodItemRepository extends FirestoreRepository<FoodItem> {
    public FoodItemRepository(Firestore firestore){
        super(firestore, "foodItems", FoodItem.class);
    }

    //Function to get all based on restaurant id
    public List<FoodItem> findAllByRestaurantId(String restaurantId) {

        QuerySnapshot snapshot = await(
                collection.whereEqualTo("restaurantId", restaurantId).get()
        );

        return snapshot.getDocuments().stream()
                .map(document -> document.toObject(FoodItem.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
