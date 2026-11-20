package com.shayanalejandra.nouri.repository.restaurant;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.restaurant.CategoryRequest;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class CategoryRequestRepository extends FirestoreRepository<CategoryRequest> {
    public CategoryRequestRepository(Firestore firestore) {
        super(firestore, "categoryRequests", CategoryRequest.class);
    }
}
