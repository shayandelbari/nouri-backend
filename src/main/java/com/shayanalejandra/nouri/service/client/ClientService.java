package com.shayanalejandra.nouri.service.client;

import java.util.ArrayList;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.client.ClientRequest;
import com.shayanalejandra.nouri.dto.client.ClientResponse;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Client profiles (clients/{uid}). The document id is the caller's uid, the same id as users/{uid},
 * so each CLIENT account has at most one profile and finding it is a direct findById(uid).
 * The uid always comes from the verified token, never from the request body.
 */
@Service
@RequiredArgsConstructor
public class ClientService {

    private final ClientRepository clientRepository;
    private final UserService userService;

    /**
     * Creates the caller's profile, once, after POST /api/me with role CLIENT.
     * Only called from a @ClientOnly endpoint. Fails if the caller already has a profile (409)
     */
    public ClientResponse createClientProfile(String uid, ClientRequest request) {
        Client client = new Client();
        client.setName(request.name());
        //dob LocalDate -> String: LocalDate.toString() always gives "yyyy-MM-dd"
        client.setDob(request.dob() != null ? request.dob().toString() : null);
        client.setPhone(request.phone());
        client.setLocation(request.location());
        //Boolean.TRUE.equals(...) is false for both null and false, so a missing field means "off"
        client.setNotifyFavorites(Boolean.TRUE.equals(request.notifyFavorites()));
        client.setAllergenFilter(request.allergenFilter() != null ? request.allergenFilter() : new ArrayList<>());

        //create(id, ...) uses Firestore's create(): it refuses to overwrite, so a second profile
        //throws DocumentAlreadyExistsException, which becomes a 409 here (same as UserService.createMe)
        try {
            Client saved = clientRepository.create(uid, client);
            //users/{uid}.profileComplete = true: from now on @ClientOnly endpoints let this account in
            userService.markProfileComplete(uid);
            return ClientResponse.from(saved);
        } catch (DocumentAlreadyExistsException e) {
            throw new ConflictException("A client profile already exists for this user");
        }
    }

    /** The caller's profile. 404 if they never created one. */
    public ClientResponse getClientProfile(String uid) {
        return ClientResponse.from(findClient(uid));
    }

    /** Replaces the editable fields of the caller's profile. 404 if they never created one. */
    public ClientResponse updateClientProfile(String uid, ClientRequest request) {
        Client client = findClient(uid);

        //Same fields as create; the id (uid) and stripeCustomerId are never changed here
        client.setName(request.name());
        client.setDob(request.dob() != null ? request.dob().toString() : null);
        client.setPhone(request.phone());
        client.setLocation(request.location());
        client.setNotifyFavorites(Boolean.TRUE.equals(request.notifyFavorites()));
        client.setAllergenFilter(request.allergenFilter() != null ? request.allergenFilter() : new ArrayList<>());

        //save(): the client already has an id (the uid), so the existing document is replaced
        return ClientResponse.from(clientRepository.save(client));
    }


    /** Help function: findById returns an Optional; orElseThrow gives the client or throws 404 */
    private Client findClient(String uid) {
        return clientRepository.findById(uid)
                .orElseThrow(() -> new NotFoundException("No client profile for this user yet"));
    }
}
