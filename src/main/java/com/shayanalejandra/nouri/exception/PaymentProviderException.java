package com.shayanalejandra.nouri.exception;

/**
 * A call to Stripe failed (network, wrong key, Stripe refused the request). Becomes 502 Bad Gateway:
 * our server is fine, but the payment provider it depends on didn't answer as expected.
 * The Stripe details are logged, never sent to the client.
 */
public class PaymentProviderException extends RuntimeException {

    public PaymentProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
