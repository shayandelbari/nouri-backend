package com.shayanalejandra.nouri.repository.order;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class CartRepository extends FirestoreRepository<Cart> {
    public CartRepository(Firestore firestore) {
        super(firestore, "carts", Cart.class);
    }
}
