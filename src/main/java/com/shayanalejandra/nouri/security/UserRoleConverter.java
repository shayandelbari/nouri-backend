package com.shayanalejandra.nouri.security;

import java.util.ArrayList;
import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.FirestoreAccessException;
import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;

import lombok.RequiredArgsConstructor;

/**
 * Runs once per request, after Spring has verified the Firebase ID token, and decides what the caller is:
 *   ROLE_ADMIN, ROLE_RESTAURANT or ROLE_CLIENT      from users/{uid}.role
 *   PROFILE_COMPLETE                                once the client/restaurant profile exists (onboarding done)
 * The role annotations then check these on each controller method:
 *   @ClientOnly / @RestaurantOnly                 role + PROFILE_COMPLETE (almost every endpoint)
 *   @ClientOnboarding / @RestaurantOnboarding     role only (creating and reading your own profile)
 *   @AdminOnly                                    ROLE_ADMIN (admins have no profile)
 *
 * Nothing at all (so every annotated endpoint answers 403) when the caller never called POST /api/me
 * or the account is SUSPENDED. Endpoints without an annotation (/api/me, public browsing) still work.
 *
 * Normally this is one Firestore read (users/{uid}). Only while profileComplete is still false does it
 * also check the profile collection: if the profile is there (an account from before this flag existed,
 * or a flag write that failed), it sets the flag so later requests skip that check.
 *
 * Not a Spring bean on purpose: SecurityConfig creates it. A @Component Converter would also be
 * registered as a web request converter and picked up by @WebMvcTest.
 */
@RequiredArgsConstructor
public class UserRoleConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    public static final String PROFILE_COMPLETE = "PROFILE_COMPLETE";

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final RestaurantRepository restaurantRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String uid = jwt.getSubject();
        List<GrantedAuthority> authorities = new ArrayList<>();

        userRepository.findById(uid)
                .filter(user -> user.getStatus() == User.AccountStatus.ACTIVE)
                .filter(user -> user.getRole() != null)
                .ifPresent(user -> {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
                    if (hasProfile(user)) {
                        authorities.add(new SimpleGrantedAuthority(PROFILE_COMPLETE));
                    }
                });

        //Principal stays the Jwt, so @CurrentUid (token.subject) keeps working
        return new JwtAuthenticationToken(jwt, authorities, uid);
    }

    private boolean hasProfile(User user) {
        if (user.isProfileComplete()) {
            return true;
        }
        boolean exists = switch (user.getRole()) {
            case CLIENT -> clientRepository.existsById(user.getId());
            case RESTAURANT -> restaurantRepository.existsById(user.getId());
            case ADMIN -> false; //admins have no profile; @AdminOnly doesn't ask for one
        };
        if (exists) {
            try {
                userRepository.markProfileComplete(user.getId());
            } catch (FirestoreAccessException e) {
                //The profile exists either way; the flag is only a shortcut, so the next request tries again
            }
        }
        return exists;
    }
}
