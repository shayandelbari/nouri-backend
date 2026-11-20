package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class FoodItemRepository extends FirestoreRepository<FoodItem> {
    public FoodItemRepository(Firestore firestore){
        super(firestore, "foodItems", FoodItem.class);
    }
}
