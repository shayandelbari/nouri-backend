package com.shayanalejandra.nouri.repository.feedback;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.feedback.Report.ReportStatus;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/** The "reports" collection. One document per reported order, see idFor. */
@Repository
public class ReportRepository extends FirestoreRepository<Report> {

    //Firestore refuses a WriteBatch with more than 500 writes
    private static final int MAX_WRITES_PER_BATCH = 500;

    public ReportRepository(Firestore fireStore){
        super(fireStore, "reports", Report.class);
    }

    /**
     * A SHA-256 hash, i.e. a fingerprint of the two ids. Used with (clientId, transactionId) as the document id:
     * the same order always gives the same id, so nobody can report an order twice, but neither id can be read
     * from it. Used with (clientId, restaurantId) as Report.reporterKey. (Someone with database access and the list of all uids could still
     * recompute the fingerprints and compare: this hides the author, it isn't perfect anonymity.)
     */
    public static String idFor(String clientId, String restaurantId) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((clientId + ":" + restaurantId).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java version has SHA-256", e);
        }
    }

    /** A restaurant's OPEN reports. */
    public List<Report> findAllOpenByRestaurantId(String restaurantId) {
        return toReports(openOf(restaurantId));
    }

    /** Every OPEN report, for all restaurants. */
    public List<Report> findAllOpen() {
        return toReports(collection.whereEqualTo("status", ReportStatus.OPEN.name()));
    }

    /** Marks a restaurant's OPEN reports as RESOLVED, in batches of 500 (same pattern as FavoriteRepository). */
    public void resolveAllByRestaurantId(String restaurantId) {
        List<QueryDocumentSnapshot> documents = await(openOf(restaurantId).get()).getDocuments();

        for (int start = 0; start < documents.size(); start += MAX_WRITES_PER_BATCH) {
            WriteBatch batch = collection.getFirestore().batch();
            documents.subList(start, Math.min(start + MAX_WRITES_PER_BATCH, documents.size()))
                    .forEach(document -> batch.update(document.getReference(),
                            "status", ReportStatus.RESOLVED.name()));
            await(batch.commit());
        }
    }

    private Query openOf(String restaurantId) {
        return collection.whereEqualTo("restaurantId", restaurantId)
                .whereEqualTo("status", ReportStatus.OPEN.name());
    }

    private static List<Report> toReports(Query query) {
        return await(query.get()).getDocuments().stream()
                .map(document -> document.toObject(Report.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
