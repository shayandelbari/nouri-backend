package com.shayanalejandra.nouri.service.identity;

import org.springframework.stereotype.Service;

import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.shayanalejandra.nouri.exception.AuthProviderException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The only class that talks to Firebase Authentication (the sign-in accounts, not the Firestore documents).
 * Same idea as PaymentService for Stripe: it holds no rules, UserService decides when to call it.
 * Every FirebaseAuthException becomes an AuthProviderException (502), so callers don't need try/catch.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FirebaseAuthService {

    //Admin SDK client, created in FirebaseConfig
    private final FirebaseAuth firebaseAuth;

    /**
     * Deletes the sign-in account: the uid can't log in or get new ID tokens anymore.
     * An account that is already gone counts as deleted (USER_NOT_FOUND is ignored),
     * so retrying a half-finished account deletion (ClientService.deleteClientAccount) still succeeds.
     * Note: ID tokens already issued stay valid until they expire (max 1 hour).
     */
    public void deleteUser(String uid) {
        try {
            firebaseAuth.deleteUser(uid);
        } catch (FirebaseAuthException e) {
            if (e.getAuthErrorCode() == AuthErrorCode.USER_NOT_FOUND) {
                //Normal on a retry of a half-finished deletion, so info and not an error
                log.info("Firebase Auth account {} was already deleted", uid);
                return;
            }
            throw new AuthProviderException("Could not delete the Firebase Auth account " + uid, e);
        }
    }
}
