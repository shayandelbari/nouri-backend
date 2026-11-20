package com.shayanalejandra.nouri.repository.client;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class FavoriteRepository extends FirestoreRepository<Favorite> {
    public FavoriteRepository(Firestore fireStore){
        super(fireStore, "favorites", Favorite.class);
    }

}
