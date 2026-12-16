package com.shayanalejandra.nouri.repository.order;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * carts/{clientId}: ONE cart per client (like Uber Eats), so the document id is the client's uid
 * (same idea as clients/{uid}). Every item in it is from the same branch (Cart.branchId).
 * The cart only holds posting ids and quantities; prices are read live from the postings.
 */
@Repository
public class CartRepository extends FirestoreRepository<Cart> {
    public CartRepository(Firestore firestore) {
        super(firestore, "carts", Cart.class);
    }
}
