package com.shayanalejandra.nouri.service.client;

import java.util.ArrayList;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.client.ClientRequest;
import com.shayanalejandra.nouri.dto.client.ClientResponse;
import com.shayanalejandra.nouri.entity.client.Client;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.client.FavoriteRepository;
import com.shayanalejandra.nouri.repository.notification.NotificationRepository;
import com.shayanalejandra.nouri.repository.order.CartRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Client profiles (clients/{uid}). The document id is the caller's uid, the same id as users/{uid},
 * so each CLIENT account has at most one profile and finding it is a direct findById(uid).
 * The uid always comes from the verified token, never from the request body.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ClientService {

    private final ClientRepository clientRepository;
    private final UserService userService;
    //Used by deleteClientAccount only: the open-orders check, and removing the client's cart, favorites and notifications
    private final TransactionRepository transactionRepository;
    private final CartRepository cartRepository;
    private final FavoriteRepository favoriteRepository;
    private final NotificationRepository notificationRepository;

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
            //Only the uid: name, phone, dob and location are personal data
            log.info("Client profile {} created", uid);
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

    /**
     * Deletes the caller's whole client account: carts/{uid}, its favorites and notifications,
     * clients/{uid}, users/{uid} and finally the Firebase Auth account (UserService.deleteAccount).
     * Kept on purpose: transactions (restaurants' order history and tax records) and reviews.
     * They keep the clientId, which then points to no profile: show their author as "Deleted user".
     * Reports are kept too, but never hold a clientId.
     * Fails if the account isn't a client (403) or has an order in progress, PENDING_PAYMENT or PAID (409).
     * Every step can run again: if one fails halfway, the user can still sign in and call this again to finish.
     */
    public void deleteClientAccount(String uid) {
        //The role is checked here, not with a role annotation (see ClientController.deleteClientAccount): a previous
        //attempt may have already deleted clients/{uid} or users/{uid} and then failed, and the retry must still be
        //able to finish. A missing account is fine, another role isn't.
        userService.findAccount(uid).ifPresent(user -> {
            if (user.getRole() != User.UserRole.CLIENT) {
                throw new ForbiddenException("Only a CLIENT account can be deleted here");
            }
        });

        //Same check as checkout (TransactionRepository.existsOpenByClientId): no deleting with money or food in flight
        if (transactionRepository.existsOpenByClientId(uid)) {
            throw new ConflictException("You have an order in progress. Wait until it is picked up or cancelled.");
        }

        //Repositories directly: removing everything of the client has no rules of its own,
        //and CartService/FavoriteService are for clients that still have their profile (@ClientOnly endpoints)
        cartRepository.deleteById(uid); //carts/{uid}: one cart per client
        favoriteRepository.deleteAllByClientId(uid);
        notificationRepository.deleteAllByRecipientUid(uid);
        clientRepository.deleteById(uid);
        log.info("Client {} data deleted (cart, favorites, notifications, profile)", uid);

        //Last: users/{uid}, then the sign-in account (logs "Account ... deleted" when done)
        userService.deleteAccount(uid);
    }

    /** Help function: findById returns an Optional; orElseThrow gives the client or throws 404 */
    private Client findClient(String uid) {
        return clientRepository.findById(uid)
                .orElseThrow(() -> new NotFoundException("No client profile for this user yet"));
    }
}
