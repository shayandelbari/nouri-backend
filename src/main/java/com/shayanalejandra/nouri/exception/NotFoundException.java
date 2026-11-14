package com.shayanalejandra.nouri.exception;

/** The requested thing doesn't exist (or the caller has no record yet). Becomes 404 Not Found. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
