package com.shayanalejandra.nouri.exception;

/**
 * A call to Firebase Cloud Storage failed (network, permissions, wrong bucket name).
 * Becomes 502 Bad Gateway, like PaymentProviderException and AuthProviderException: our server is fine,
 * but the file storage it depends on didn't answer as expected. The details are logged, never sent to the client.
 */
public class StorageProviderException extends RuntimeException {

    public StorageProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
