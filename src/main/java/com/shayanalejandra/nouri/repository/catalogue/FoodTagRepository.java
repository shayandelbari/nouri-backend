package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.catalogue.FoodTag;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class FoodTagRepository extends FirestoreRepository<FoodTag> {
    public FoodTagRepository(Firestore firestore){
        super(firestore, "foodTags", FoodTag.class);
    }
}
