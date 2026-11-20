package com.shayanalejandra.nouri.repository.restaurant;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.restaurant.RestaurantCategory;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class RestaurantCategoryRepository extends FirestoreRepository<RestaurantCategory> {
    public RestaurantCategoryRepository(Firestore firestore) {
        super(firestore, "restaurantCategories", RestaurantCategory.class);
    }

}
