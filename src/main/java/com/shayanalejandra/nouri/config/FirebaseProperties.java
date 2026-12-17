package com.shayanalejandra.nouri.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from the {@code firebase.*} keys in application.yaml.
 *
 * @param credentialsPath path of the service account key (JSON)
 * @param startupCheck    pings Firestore once at startup (FirestoreStartupCheck)
 * @param storageBucket   Cloud Storage bucket for uploaded images (StorageService), e.g. "my-project.firebasestorage.app"
 */
@ConfigurationProperties(prefix = "firebase")
public record FirebaseProperties(String credentialsPath, boolean startupCheck, String storageBucket) {
}
