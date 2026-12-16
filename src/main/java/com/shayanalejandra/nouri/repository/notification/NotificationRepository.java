package com.shayanalejandra.nouri.repository.notification;

import java.util.List;
import java.util.Objects;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * The "notifications" collection: every user's inbox, told apart by recipientUid.
 * Top-level rather than under users/{uid}, like favorites, so it works with FirestoreRepository.
 */
@Repository
public class NotificationRepository extends FirestoreRepository<Notification> {

    //Firestore refuses a WriteBatch with more than 500 writes
    private static final int MAX_WRITES_PER_BATCH = 500;

    public NotificationRepository(Firestore firestore) {
        super(firestore, "notifications", Notification.class);
    }

    /**
     * One page of a user's notifications, newest first.
     * before = createdAt of the last one already shown, to get the next page; null = first page.
     * Filtering on one field and sorting by another needs a composite index in Firestore:
     * notifications: recipientUid ascending, createdAt descending.
     */
    public List<Notification> findPageByRecipientUid(String recipientUid, Timestamp before, int limit) {
        Query query = collection.whereEqualTo("recipientUid", recipientUid);
        if (before != null) {
            query = query.whereLessThan("createdAt", before);
        }
        return await(query.orderBy("createdAt", Query.Direction.DESCENDING).limit(limit).get())
                .getDocuments().stream()
                .map(document -> document.toObject(Notification.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * How many unread notifications a user has (the badge).
     * count(): Firestore counts on its side and sends back only the number, not the documents.
     */
    public long countUnreadByRecipientUid(String recipientUid) {
        return await(unreadOf(recipientUid).count().get()).getCount();
    }

    /** Marks one notification as read, changing only that field. */
    public void markRead(String id) {
        await(collection.document(id).update("read", true));
    }

    /** Marks all of a user's notifications as read, in batches of 500 (same pattern as FavoriteRepository). */
    public void markAllReadByRecipientUid(String recipientUid) {
        List<QueryDocumentSnapshot> documents = await(unreadOf(recipientUid).get()).getDocuments();

        for (int start = 0; start < documents.size(); start += MAX_WRITES_PER_BATCH) {
            WriteBatch batch = collection.getFirestore().batch();
            documents.subList(start, Math.min(start + MAX_WRITES_PER_BATCH, documents.size()))
                    .forEach(document -> batch.update(document.getReference(), "read", true));
            await(batch.commit());
        }
    }

    /** Help function: the query for a user's unread notifications (two whereEqualTo = AND, no composite index needed) */
    private Query unreadOf(String recipientUid) {
        return collection.whereEqualTo("recipientUid", recipientUid).whereEqualTo("read", false);
    }
}
