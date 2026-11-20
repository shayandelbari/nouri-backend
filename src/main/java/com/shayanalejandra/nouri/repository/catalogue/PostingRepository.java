package com.shayanalejandra.nouri.repository.catalogue;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class PostingRepository extends FirestoreRepository<Posting> {
    public PostingRepository(Firestore firestore){
        super(firestore, "postings", Posting.class);
    }

}
