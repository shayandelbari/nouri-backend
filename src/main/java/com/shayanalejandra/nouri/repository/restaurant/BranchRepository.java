package com.shayanalejandra.nouri.repository.restaurant;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class BranchRepository extends FirestoreRepository<Branch> {
    public BranchRepository(Firestore firestore) {
        super(firestore, "branches", Branch.class);
    }
}
