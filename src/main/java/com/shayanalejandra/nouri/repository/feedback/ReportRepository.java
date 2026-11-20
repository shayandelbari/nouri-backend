package com.shayanalejandra.nouri.repository.feedback;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepository extends FirestoreRepository<Report> {
    public ReportRepository(Firestore fireStore){
        super(fireStore, "reports", Report.class);
    }

}
