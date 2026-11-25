package com.shayanalejandra.nouri.exception;

/**
 * The caller is signed in but isn't allowed to do this
 * (e.g. a restaurant tries to change another restaurant's food item). Becomes 403 Forbidden.
 * Named Forbidden rather than AccessDenied so it can't be confused with Spring Security's
 * org.springframework.security.access.AccessDeniedException.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
