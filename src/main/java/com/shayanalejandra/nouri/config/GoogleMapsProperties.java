package com.shayanalejandra.nouri.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from the {@code google-maps.*} keys in application.yaml.
 *
 * @param apiKey Google Maps key, from the GOOGLE_MAPS_API_KEY environment variable, never from the code or git.
 *               Restrict it to the Geocoding API in Google Cloud console, so a leaked key can't be used for more
 */
@ConfigurationProperties(prefix = "google-maps")
public record GoogleMapsProperties(String apiKey) {
}
