package com.shayanalejandra.nouri.repository.identity;

import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.identity.User;

/** The "users" collection. Document id = Firebase Auth uid. */
@Repository
public class UserRepository extends FirestoreRepository<User> {

    public UserRepository(Firestore firestore) {
        super(firestore, "users", User.class);
    }

    /** Sets users/{uid}.profileComplete = true, changing only that field. */
    public void markProfileComplete(String uid) {
        await(collection.document(uid).update("profileComplete", true));
    }
}
