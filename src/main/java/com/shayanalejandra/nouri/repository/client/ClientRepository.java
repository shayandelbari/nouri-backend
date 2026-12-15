package com.shayanalejandra.nouri.repository.client;

import com.google.cloud.firestore.Firestore;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.repository.FirestoreRepository;
import org.springframework.stereotype.Repository;

/**
 * The "clients" collection. Document id = the client's Firebase uid (clients/{uid}).
 * Everything it needs (findById, create, save) is inherited from FirestoreRepository.
 */
@Repository
public class ClientRepository extends FirestoreRepository<Client> {
    public ClientRepository(Firestore fireStore){
        super(fireStore, "clients", Client.class);
    }
}
