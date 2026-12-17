package com.shayanalejandra.nouri.config;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/**
 * One console line per request, for every endpoint at once (new endpoints are logged without touching them):
 *   POST /api/cart/items -> 200 (42 ms) uid=abc123
 *   GET /api/orders/x1 -> 403 (8 ms) uid=def456
 *   GET /api/me -> 401 (3 ms) uid=-          (no token or a bad one)
 * The reason for a 4xx/5xx is logged by GlobalExceptionHandler, and the business event (order paid...) by the service.
 *
 * Only the method, path, status, time and uid: never headers (the token is in Authorization), query strings
 * or bodies, which can hold personal data. uid=- means the request had no valid Firebase token
 * (e.g. the Stripe webhook, or a 401).
 *
 * uid=hidden for /api/reports: reports are deidentified, so the log must not show who sent one either.
 *
 * Not a @Component on purpose: SecurityConfig adds it inside the security chain, right after
 * SecurityContextHolderFilter. There the caller's token has been read once the request comes back,
 * and 401s from a missing or bad token are logged too. As a @Component Spring Boot would also run it
 * outside the chain, where the uid is already gone.
 */
@Slf4j
public class RequestLoggingFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.currentTimeMillis();
        boolean failed = false;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            //No handler turned it into a response: the status still says 200 here, but the caller gets a 500.
            //Rethrown unchanged, so Spring logs the stack trace and answers as before
            failed = true;
            throw e;
        } finally {
            long millis = System.currentTimeMillis() - start;
            log.info("{} {} -> {} ({} ms) uid={}", request.getMethod(), request.getRequestURI(),
                    failed ? 500 : response.getStatus(), millis,
                    isReport(request) ? "hidden" : callerUid());
        }
    }

    /** Help function: true for /api/reports and everything under it */
    private static boolean isReport(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/api/reports") || path.startsWith("/api/reports/");
    }

    /** Help function: the uid from the verified token (same value as @CurrentUid), or "-" if there is none */
    private static String callerUid() {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        if (caller != null && caller.getPrincipal() instanceof Jwt token) {
            return token.getSubject();
        }
        return "-";
    }
}
