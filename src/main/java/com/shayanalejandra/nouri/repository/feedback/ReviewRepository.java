package com.shayanalejandra.nouri.repository.feedback;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.feedback.Review;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class ReviewRepository extends FirestoreRepository<Review> {
    public ReviewRepository(Firestore fireStore){
        super(fireStore, "reports", Review.class);
    }
}
