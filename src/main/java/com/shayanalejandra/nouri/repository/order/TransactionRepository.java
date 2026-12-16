package com.shayanalejandra.nouri.repository.order;

import java.util.List;
import java.util.Objects;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * The "transactions" collection (auto-generated ids): one document per order.
 * Not to be confused with a Firestore transaction (FirestoreRepository.runInTransaction).
 */
@Repository
public class TransactionRepository extends FirestoreRepository<Transaction> {
    public TransactionRepository(Firestore firestore) {
        super(firestore, "transactions", Transaction.class);
    }

    /** A client's order history. */
    public List<Transaction> findAllByClientId(String clientId) {
        return findAllWhere("clientId", clientId);
    }

    /**
     * True if the client has an order that isn't finished yet (PENDING_PAYMENT or PAID).
     * Used before checkout: a client has one order at a time.
     * whereIn("status", [...]): matches any of the listed values (same as PostingRepository.existsOpenByFoodItemId)
     */
    public boolean existsOpenByClientId(String clientId) {
        return !await(collection.whereEqualTo("clientId", clientId)
                .whereIn("status", List.of(Transaction.TransactionStatus.PENDING_PAYMENT.name(),
                        Transaction.TransactionStatus.PAID.name()))
                .limit(1).get()).isEmpty();
    }

    /** A restaurant's orders, from every branch. */
    public List<Transaction> findAllByRestaurantId(String restaurantId) {
        return findAllWhere("restaurantId", restaurantId);
    }

    /**
     * Every order in one status. Used by OrderScheduler (PENDING_PAYMENT for the payment timeout, PAID for no-shows,
     * CANCELLED for refund retries). The time filter (createdAt, pickupEnd) is done in TransactionService:
     * an equality + a range filter on another field would need a composite index in Firestore.
     */
    public List<Transaction> findAllByStatus(Transaction.TransactionStatus status) {
        return findAllWhere("status", status.name());
    }

    /** Help function: one whereEqualTo query, documents -> toObject(Transaction.class) -> List (same pattern as FavoriteRepository) */
    private List<Transaction> findAllWhere(String field, String value) {
        return await(collection.whereEqualTo(field, value).get()).getDocuments().stream()
                .map(document -> document.toObject(Transaction.class))
                .filter(Objects::nonNull)
                .toList();
    }
}
