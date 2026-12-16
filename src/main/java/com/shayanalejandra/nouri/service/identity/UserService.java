package com.shayanalejandra.nouri.service.identity;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.dto.user.MeResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;

import lombok.RequiredArgsConstructor;

/**
 * Account records (users/{uid}). The uid and email passed in must come from the
 * verified Firebase ID token, never from the request body.
 * Also holds the checks other services start with: requireRole (account + role)
 * and requireProfile (account + role + that role's profile document).
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    //Only read here, to check that a profile exists (ClientService/RestaurantService hold the rules for changing them).
    //Repositories rather than those services: they already depend on UserService, so using them would be a cycle
    private final ClientRepository clientRepository;
    private final RestaurantRepository restaurantRepository;

    /** Creates the caller's account with the role they picked at sign-up. One per uid. */
    public MeResponse createMe(String uid, String email, CreateMeRequest request) {
        User user = new User(null, email, toUserRole(request.role())); // username: asked later in onboarding

        try {
            return MeResponse.from(userRepository.create(uid, user));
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

    /** Returns the caller's account if it has this role. 403 otherwise (e.g. a client creating food items). */
    public User requireRole(String uid, User.UserRole role) {
        User user = userRepository.findById(uid)
                .orElseThrow(() -> new ForbiddenException("No account for this user yet"));

        if (user.getRole() != role) {
            throw new ForbiddenException("Only a " + role + " account can do this");
        }
        return user;
    }

    /**
     * requireRole + the role's profile must exist: clients/{uid} for CLIENT, restaurants/{uid} for RESTAURANT
     * (profiles use the same uid as users/{uid}, so it's a direct existsById).
     * Used by every client/restaurant action except creating that profile, which only needs requireRole.
     * 403 if the role is wrong or the profile hasn't been created yet.
     * ADMIN has no profile collection: admin methods keep using requireRole.
     */
    public User requireProfile(String uid, User.UserRole role) {
        User user = requireRole(uid, role);

        //A switch so adding a UserRole without deciding where its profile lives won't compile
        boolean hasProfile = switch (role) {
            case CLIENT -> clientRepository.existsById(uid);
            case RESTAURANT -> restaurantRepository.existsById(uid);
            case ADMIN -> throw new IllegalArgumentException("ADMIN accounts have no profile, use requireRole");
        };

        if (!hasProfile) {
            throw new ForbiddenException("Create your " + role.name().toLowerCase() + " profile first");
        }
        return user;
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
