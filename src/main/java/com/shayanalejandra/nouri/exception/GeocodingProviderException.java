package com.shayanalejandra.nouri.exception;

/**
 * A call to Google's Geocoding API failed (network, wrong key, quota). Becomes 502 Bad Gateway, like
 * PaymentProviderException. Not for an address Google can't find: that's the caller's mistake (BadRequestException).
 */
public class GeocodingProviderException extends RuntimeException {

    public GeocodingProviderException(String message) {
        super(message);
    }

    public GeocodingProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
