package com.shayanalejandra.nouri.exception;

/** A Firestore read or write failed (network, permissions, timeout...). Unchecked on purpose. */
public class FirestoreAccessException extends RuntimeException {

    public FirestoreAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
