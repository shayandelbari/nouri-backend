package com.shayanalejandra.nouri.repository.feedback;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/** The "reports" collection (auto-generated ids). Admins list them all with the inherited findAll(). */
@Repository
public class ReportRepository extends FirestoreRepository<Report> {
    public ReportRepository(Firestore fireStore){
        super(fireStore, "reports", Report.class);
    }

    /** The reports a client has sent. */
    public List<Report> findAllByClientId(String clientId) {
        //Documents -> stream -> toObject(Report.class) on each -> drop nulls -> List (same pattern as PostingRepository)
        return await(collection.whereEqualTo("clientId", clientId).get()).getDocuments().stream()
                .map(document -> document.toObject(Report.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
