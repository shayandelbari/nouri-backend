package com.shayanalejandra.nouri.service.identity;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.dto.user.MeResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Account records (users/{uid}). The uid and email passed in must come from the
 * verified Firebase ID token, never from the request body.
 * Roles and onboarding are checked by Spring Security (security/UserRoleConverter + the role annotations);
 * markProfileComplete is how a new profile gets recorded on the account.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    //Deletes the sign-in account when the account is deleted (deleteAccount)
    private final FirebaseAuthService firebaseAuthService;

    /** Creates the caller's account with the role they picked at sign-up. One per uid. */
    public MeResponse createMe(String uid, String email, CreateMeRequest request) {
        User user = new User(null, email, toUserRole(request.role())); // username: asked later in onboarding

        try {
            MeResponse created = MeResponse.from(userRepository.create(uid, user));
            //uid and role only: the email is personal data and stays out of the logs
            log.info("Account {} created as {}", uid, user.getRole());
            return created;
        } catch (DocumentAlreadyExistsException e) {
            throw new ConflictException("An account already exists for this user");
        }
    }

    /** The caller's account. 404 means they signed up in Firebase but never called POST /api/me. */
    public MeResponse getMe(String uid) {
        return userRepository.findById(uid)
                .map(MeResponse::from)
                .orElseThrow(() -> new NotFoundException("No account for this user yet"));
    }

    /**
     * The caller's account, or empty if users/{uid} doesn't exist. Unlike getMe, a missing account isn't an error:
     * account deletion uses it so a retry still works after a previous attempt already removed users/{uid}.
     */
    public Optional<User> findAccount(String uid) {
        return userRepository.findById(uid);
    }

    /**
     * Deletes users/{uid}, then the Firebase Auth account (FirebaseAuthService.deleteUser), in that order.
     * Called last by the profile's own deletion (ClientService.deleteClientAccount), after that role's data is gone.
     * Auth goes last on purpose: if anything before it fails, the user can still sign in and retry.
     * Deleting a document that's already gone does nothing, so a retry can safely run this again.
     */
    public void deleteAccount(String uid) {
        userRepository.deleteById(uid);
        firebaseAuthService.deleteUser(uid);
        log.info("Account {} deleted (users/{} and its Firebase Auth sign-in)", uid, uid);
    }

    /**
     * Records that the caller finished onboarding (users/{uid}.profileComplete = true).
     * Called by ClientService/RestaurantService right after the profile document is created.
     * From the next request on, UserRoleConverter gives the caller PROFILE_COMPLETE, which
     * @ClientOnly / @RestaurantOnly endpoints require.
     */
    public void markProfileComplete(String uid) {
        userRepository.markProfileComplete(uid);
    }

    /** Sign-up roles -> stored roles. A switch so adding a SignupRole without handling it won't compile. */
    private static User.UserRole toUserRole(CreateMeRequest.SignupRole role) {
        return switch (role) {
            case CLIENT -> User.UserRole.CLIENT;
            case RESTAURANT -> User.UserRole.RESTAURANT;
        };
    }
}
