package com.shayanalejandra.nouri.repository;

import java.util.*;
import java.util.concurrent.ExecutionException;

import com.google.api.core.ApiFuture;
import com.google.api.gax.rpc.ApiException;
import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.firestore.*;
import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.FirestoreAccessException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;

/**
 * Shared read/write operations for one Firestore collection.
 * Each repository extends this with its collection name and entity class,
 * e.g. {@code UserRepository extends FirestoreRepository<User>} for "users".
 */
public abstract class FirestoreRepository<T extends BaseEntity> {

    protected final CollectionReference collection;
    private final Class<T> type;

    protected FirestoreRepository(Firestore firestore, String collectionName, Class<T> type) {
        this.collection = firestore.collection(collectionName);
        this.type = type;
    }

    public Optional<T> findById(String id) {
        DocumentSnapshot snapshot = await(collection.document(id).get());
        return snapshot.exists() ? Optional.of(snapshot.toObject(type)) : Optional.empty();
    }

    /**
     * Loads many documents in one round-trip instead of one call per id.
     * Ids with no document are simply left out of the map. Always returns a mutable map,
     * so get(null) is safe for callers.
     */
    public Map<String, T> findAllByIds(Collection<String> ids) {
        DocumentReference[] refs = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .map(collection::document)
                .toArray(DocumentReference[]::new);
        Map<String, T> result = new HashMap<>();
        if (refs.length == 0) {
            return result; // getAll() with no references isn't allowed
        }
        List<DocumentSnapshot> snapshots = await(collection.getFirestore().getAll(refs));
        for (DocumentSnapshot snapshot : snapshots) {
            if (snapshot.exists()) {
                result.put(snapshot.getId(), snapshot.toObject(type));
            }
        }
        return result;
    }

    public boolean existsById(String id) {
        return await(collection.document(id).get()).exists();
    }

    /**
     * Creates a document with a chosen id (e.g. users/{uid}).
     * Fails with DocumentAlreadyExistsException instead of overwriting an existing one.
     * Returns the saved document, including the timestamps Firestore filled in.
     */
    public T create(String id, T entity) {
        DocumentReference ref = collection.document(id);
        entity.setCreatedAt(null); // null = let @ServerTimestamp fill it
        entity.setUpdatedAt(null);
        try {
            ref.create(entity).get();
        } catch (ExecutionException e) {
            if (isAlreadyExists(e)) {
                throw new DocumentAlreadyExistsException(collection.getId() + "/" + id + " already exists", e);
            }
            throw new FirestoreAccessException("Could not create " + collection.getId() + "/" + id, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FirestoreAccessException("Interrupted while creating " + collection.getId() + "/" + id, e);
        }
        return await(ref.get()).toObject(type);
    }

    /**
     * Inserts or replaces a document. With no id, Firestore generates one.
     * Returns the saved document, including the timestamps Firestore filled in.
     */
    public T save(T entity) {
        DocumentReference ref = (entity.getId() == null)
                ? collection.document()
                : collection.document(entity.getId());
        entity.setUpdatedAt(null); // null = let @ServerTimestamp refresh it
        await(ref.set(entity));
        return await(ref.get()).toObject(type);
    }

    /**
     * Waits for a Firestore call and turns its checked exceptions into one unchecked one,
     * so services don't need try/catch around every read and write.
     */
    protected static <R> R await(ApiFuture<R> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // keep the "interrupted" signal for whoever called us
            throw new FirestoreAccessException("Interrupted while waiting for Firestore", e);
        } catch (ExecutionException e) {
            throw new FirestoreAccessException("Firestore call failed", e.getCause());
        }
    }

    /** True if Firestore refused the write because the document already exists. */
    private static boolean isAlreadyExists(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ApiException api
                    && api.getStatusCode().getCode() == StatusCode.Code.ALREADY_EXISTS) {
                return true;
            }
            if (t instanceof FirestoreException fe) {
                io.grpc.Status status = fe.getStatus(); // read once: it may be null
                if (status != null && status.getCode() == io.grpc.Status.Code.ALREADY_EXISTS) {
                    return true;
                }
            }
        }
        return false;
    }

    public void deleteById(String id){
        //Await already handles any unforeseen errors
        await(collection.document(id).delete());
    }

    // -- Firestore transactions --
    // Used when several documents must change all-or-nothing (checkout: reduce stock + create the order + delete the cart).
    // Inside a transaction, every read must happen before the first write.

    /**
     * Runs work inside one Firestore transaction (firestore.runTransaction) and returns its result.
     * If another request changes a document this transaction read, Firestore re-runs work from the start.
     * A NotFound/Forbidden/Conflict exception thrown inside work cancels the transaction (nothing is written)
     * and reaches the service unchanged, so it still becomes a 404/403/409.
     */
    public <R> R runInTransaction(Transaction.Function<R> work) {
        try {
            return collection.getFirestore().runTransaction(work).get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof NotFoundException
                    || e.getCause() instanceof ForbiddenException
                    || e.getCause() instanceof ConflictException) {
                throw (RuntimeException) e.getCause();
            }
            throw new FirestoreAccessException("Firestore transaction failed", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FirestoreAccessException("Interrupted while running a Firestore transaction", e);
        }
    }

    /** findById inside a transaction: transaction.get(document) also locks the document until the commit. */
    public Optional<T> findById(Transaction transaction, String id) {
        DocumentSnapshot snapshot = await(transaction.get(collection.document(id)));
        return snapshot.exists() ? Optional.of(snapshot.toObject(type)) : Optional.empty();
    }

    /** findAllByIds inside a transaction (transaction.getAll). Same mutable map as findAllByIds. */
    public Map<String, T> findAllByIds(Transaction transaction, Collection<String> ids) {
        DocumentReference[] refs = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .map(collection::document)
                .toArray(DocumentReference[]::new);
        Map<String, T> result = new HashMap<>();
        if (refs.length == 0) {
            return result;
        }
        for (DocumentSnapshot snapshot : await(transaction.getAll(refs))) {
            if (snapshot.exists()) {
                result.put(snapshot.getId(), snapshot.toObject(type));
            }
        }
        return result;
    }

    /**
     * save inside a transaction: transaction.set only queues the write, it happens at the commit.
     * Returns the document id (generated here when the entity has none), so the service can read it back afterwards.
     */
    public String save(Transaction transaction, T entity) {
        DocumentReference ref = (entity.getId() == null)
                ? collection.document()
                : collection.document(entity.getId());
        entity.setUpdatedAt(null); // null = let @ServerTimestamp refresh it
        transaction.set(ref, entity);
        return ref.getId();
    }

    /** deleteById inside a transaction (queued until the commit, like save). */
    public void deleteById(Transaction transaction, String id) {
        transaction.delete(collection.document(id));
    }

    /**
     * Finds all items of a Document and returns is as a list
     */
    public List<T> findAll() {
        List<T> result = new ArrayList<>();
        QuerySnapshot snapshots = await(collection.get());

        for (DocumentSnapshot snapshot : snapshots) {
            if (snapshot.exists()) {
                result.add(snapshot.toObject(type));
            }
        }
        return result;
    }
}
