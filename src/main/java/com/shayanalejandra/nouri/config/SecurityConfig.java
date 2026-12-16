package com.shayanalejandra.nouri.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Every request to /api/** must carry a valid Firebase ID token:
 *   Authorization: Bearer <idToken>
 * The clients get that token from the Firebase Auth SDK after login.
 * Controllers then read the caller's uid from the verified token (@AuthenticationPrincipal Jwt).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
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
                // Turns "Authorization: Bearer ..." into a verified Jwt, or answers 401.
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
