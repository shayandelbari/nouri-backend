package com.shayanalejandra.nouri.service;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.user.CreateMeRequest;
import com.shayanalejandra.nouri.dto.user.MeResponse;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.identity.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Account records (users/{uid}). The uid and email passed in must come from the
 * verified Firebase ID token, never from the request body.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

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

    /** Sign-up roles -> stored roles. A switch so adding a SignupRole without handling it won't compile. */
    private static User.UserRole toUserRole(CreateMeRequest.SignupRole role) {
        return switch (role) {
            case CLIENT -> User.UserRole.CLIENT;
            case RESTAURANT -> User.UserRole.RESTAURANT;
        };
    }
}
