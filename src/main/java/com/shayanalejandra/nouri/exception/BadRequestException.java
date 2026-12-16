package com.shayanalejandra.nouri.exception;

/**
 * The request itself is invalid in a way @Valid can't check
 * (e.g. a webhook call whose Stripe signature doesn't match). Becomes 400 Bad Request.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
