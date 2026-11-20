package com.shayanalejandra.nouri.exception;

/**  * The authenticated user does not have permission to perform this action
 * (e.g. a restaurant attempts to modify another restaurant's FoodItem).
 * Becomes 403 Forbidden.The request clashes with the current state (e.g. the account already exists). Becomes 409 Conflict. */
public class AccessDeniedException extends RuntimeException {
    public AccessDeniedException(String message) {
        super(message);
    }
}
