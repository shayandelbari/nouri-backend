package com.shayanalejandra.nouri.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;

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
 *
 * One exception: the Stripe webhook has no Firebase token (Stripe signs it instead), so it's permitAll
 * and has no role annotation; StripeWebhookService checks the signature before reading anything.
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
                        // Stripe can't send a Firebase token: the webhook proves itself with Stripe's signature
                        // instead, checked in PaymentService.parseWebhookEvent. Must come before /api/**.
                        .requestMatchers(HttpMethod.POST, "/api/payments/stripe/webhook").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                // Turns "Authorization: Bearer ..." into a verified Jwt (or answers 401),
                // then UserRoleConverter adds the caller's role from Firestore.
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt
                        .jwtAuthenticationConverter(new UserRoleConverter(userRepository, clientRepository, restaurantRepository))))
                // One log line per request (RequestLoggingFilter). Placed right after SecurityContextHolderFilter so it
                // wraps the token check: 401s are logged too, and the caller's uid is still known when the request ends.
                // Only logs: it doesn't change what is allowed.
                .addFilterAfter(new RequestLoggingFilter(), SecurityContextHolderFilter.class);
        return http.build();
    }
}
