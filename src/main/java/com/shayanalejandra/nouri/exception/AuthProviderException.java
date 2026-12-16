package com.shayanalejandra.nouri.exception;

/**
 * A call to Firebase Authentication failed (network, permissions, Firebase refused the request).
 * Becomes 502 Bad Gateway, like PaymentProviderException: our server is fine, but the sign-in provider
 * it depends on didn't answer as expected. The Firebase details are logged, never sent to the client.
 */
public class AuthProviderException extends RuntimeException {

    public AuthProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
