package com.shayanalejandra.nouri.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

/**
 * Creates the HTTP client for Google Maps (only GeocodingService uses it).
 * RestClient is Spring's client for calling other APIs, like HttpClient in C#.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(GoogleMapsProperties.class)
public class GoogleMapsConfig {

    @Bean
    public RestClient googleMapsClient(GoogleMapsProperties props) {
        //The app still starts without a key (same as Stripe), but saving a branch's address will fail with a 502
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.warn("GOOGLE_MAPS_API_KEY is not set: creating branches will fail until it is");
        }

        //Without time limits, a slow answer from Google would keep the restaurant's request waiting forever
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        return RestClient.builder()
                .baseUrl("https://maps.googleapis.com")
                .requestFactory(requestFactory)
                .build();
    }
}
