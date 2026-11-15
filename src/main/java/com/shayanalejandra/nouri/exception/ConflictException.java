package com.shayanalejandra.nouri.exception;

/** The request clashes with the current state (e.g. the account already exists). Becomes 409 Conflict. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
