package com.shayanalejandra.nouri.repository.order;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class TransactionRepository extends FirestoreRepository<Transaction> {
    public TransactionRepository(Firestore firestore) {
        super(firestore, "transactions", Transaction.class);
    }
}
