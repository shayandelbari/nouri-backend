package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class FoodCategoryRepository extends FirestoreRepository<FoodCategory> {
    public FoodCategoryRepository(Firestore firestore){
        super(firestore, "foodCategories", FoodCategory.class);
    }
}
