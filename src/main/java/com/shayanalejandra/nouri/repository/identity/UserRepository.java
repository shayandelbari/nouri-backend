package com.shayanalejandra.nouri.repository.identity;

import java.util.List;
import java.util.Objects;

import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import com.shayanalejandra.nouri.entity.identity.User;

/** The "users" collection. Document id = Firebase Auth uid. */
@Repository
public class UserRepository extends FirestoreRepository<User> {

    public UserRepository(Firestore firestore) {
        super(firestore, "users", User.class);
    }

    /** Every account with this role, e.g. the admins to notify. */
    public List<User> findAllByRole(User.UserRole role) {
        return await(collection.whereEqualTo("role", role.name()).get()).getDocuments().stream()
                .map(document -> document.toObject(User.class))
                .filter(Objects::nonNull)
                .toList();
    }

    /** Sets users/{uid}.profileComplete = true, changing only that field. */
    public void markProfileComplete(String uid) {
        await(collection.document(uid).update("profileComplete", true));
    }

    /**
     * Adds a device to users/{uid}.deviceIds and removes it from every other account,
     * so a shared phone only gets the notifications of whoever signed in last.
     * One WriteBatch: either all of it happens or none of it.
     * arrayUnion/arrayRemove: Firestore edits the list itself (adding twice = once), so two devices
     * registering at the same moment can't overwrite each other, unlike read + change + save.
     */
    public void addDevice(String uid, String deviceId) {
        WriteBatch batch = collection.getFirestore().batch();
        for (QueryDocumentSnapshot user : findByDevice(deviceId)) {
            if (!user.getId().equals(uid)) {
                batch.update(user.getReference(), "deviceIds", FieldValue.arrayRemove(deviceId));
            }
        }
        batch.update(collection.document(uid), "deviceIds", FieldValue.arrayUnion(deviceId));
        await(batch.commit());
    }

    /** Removes a device from users/{uid}.deviceIds. Does nothing if it isn't there. */
    public void removeDevice(String uid, String deviceId) {
        for (QueryDocumentSnapshot user : findByDevice(deviceId)) {
            if (user.getId().equals(uid)) {
                await(user.getReference().update("deviceIds", FieldValue.arrayRemove(deviceId)));
            }
        }
    }

    /** Help function: the accounts that have this device (whereArrayContains = the list includes this value) */
    private Iterable<QueryDocumentSnapshot> findByDevice(String deviceId) {
        return await(collection.whereArrayContains("deviceIds", deviceId).get()).getDocuments();
    }
}
