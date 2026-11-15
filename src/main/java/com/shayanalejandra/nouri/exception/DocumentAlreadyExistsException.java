package com.shayanalejandra.nouri.exception;

/** create() was called for an id that already has a document. Services turn this into a 409 Conflict. */
public class DocumentAlreadyExistsException extends FirestoreAccessException {

    public DocumentAlreadyExistsException(String message, Throwable cause) {
        super(message, cause);
    }
}
