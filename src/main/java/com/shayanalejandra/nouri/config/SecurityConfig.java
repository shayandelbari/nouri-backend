package com.shayanalejandra.nouri.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import com.shayanalejandra.nouri.repository.client.ClientRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.security.UserRoleConverter;

/**
 * Every request to /api/** must carry a valid Firebase ID token:
 *   Authorization: Bearer <idToken>
 * The clients get that token from the Firebase Auth SDK after login.
 * Controllers then read the caller's uid from the verified token (@CurrentUid String uid).
 *
 * Roles: UserRoleConverter turns users/{uid} into ROLE_ADMIN / ROLE_RESTAURANT / ROLE_CLIENT (+ PROFILE_COMPLETE
 * once onboarding is done), and @EnableMethodSecurity makes the role annotations in security/ (@PreAuthorize) work
 * on controller methods. A wrong role -> AccessDeniedException -> 403 in GlobalExceptionHandler.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, UserRepository userRepository,
                                                   ClientRepository clientRepository,
                                                   RestaurantRepository restaurantRepository) throws Exception {
        http
                // No cookies or server sessions: each request proves itself with its token,
                // so CSRF protection (which defends cookie-based logins) isn't needed.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                // Turns "Authorization: Bearer ..." into a verified Jwt (or answers 401),
                // then UserRoleConverter adds the caller's role from Firestore.
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt
                        .jwtAuthenticationConverter(new UserRoleConverter(userRepository, clientRepository, restaurantRepository))));
        return http.build();
    }
}
