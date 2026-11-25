package com.shayanalejandra.nouri.repository.restaurant;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class RestaurantRepository extends FirestoreRepository<Restaurant> {
    public RestaurantRepository(Firestore firestore) {
        super(firestore, "restaurants", Restaurant.class);
    }
}
