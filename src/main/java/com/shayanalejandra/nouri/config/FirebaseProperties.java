package com.shayanalejandra.nouri.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bound from the {@code firebase.*} keys in application.yaml. */
@ConfigurationProperties(prefix = "firebase")
public record FirebaseProperties(String credentialsPath, boolean startupCheck) {
}
