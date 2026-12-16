package com.shayanalejandra.nouri.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.cloud.FirestoreClient;
import com.google.firebase.messaging.FirebaseMessaging;

import lombok.extern.slf4j.Slf4j;

/**
 * Creates the single FirebaseApp for the backend and exposes Firestore, Auth, FCM and Cloud Storage as beans.
 * The Admin SDK has full access and bypasses Firestore and Storage security rules, so all trusted writes go through here.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(FirebaseProperties.class)
public class FirebaseConfig {

    @Bean
    public FirebaseApp firebaseApp(FirebaseProperties props) throws IOException {
        if (!FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.getInstance(); // devtools restarts reuse the existing app
        }

        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(loadCredentials(props))
                .build(); // project id is read from the key file
        return FirebaseApp.initializeApp(options);
    }

    @Bean
    public Firestore firestore(FirebaseApp app) {
        return FirestoreClient.getFirestore(app);
    }

    @Bean
    public FirebaseAuth firebaseAuth(FirebaseApp app) {
        return FirebaseAuth.getInstance(app);
    }

    @Bean
    public FirebaseMessaging firebaseMessaging(FirebaseApp app) {
        return FirebaseMessaging.getInstance(app);
    }

    /**
     * Cloud Storage client, used only by StorageService (uploaded images).
     * Built from the same service account key as the FirebaseApp (the Admin SDK doesn't expose its credentials).
     * Creating it sends nothing to Google, so the app still starts if the bucket isn't set up yet.
     */
    @Bean
    public Storage storage(FirebaseProperties props) throws IOException {
        if (props.storageBucket() == null || props.storageBucket().isBlank()) {
            log.warn("firebase.storage-bucket is not set: image uploads will fail until it is");
        }
        return StorageOptions.newBuilder()
                .setCredentials(loadCredentials(props))
                .build()
                .getService();
    }

    /** Help function: reads the service account key, or fails with a clear message if the file isn't there. */
    private static GoogleCredentials loadCredentials(FirebaseProperties props) throws IOException {
        Path keyPath = Path.of(props.credentialsPath());
        if (!Files.isRegularFile(keyPath)) {
            throw new IllegalStateException("Firebase service account key not found at '"
                    + keyPath.toAbsolutePath() + "'. Put the downloaded JSON there "
                    + "or set FIREBASE_CREDENTIALS_PATH.");
        }
        try (InputStream serviceAccount = new FileInputStream(keyPath.toFile())) {
            return GoogleCredentials.fromStream(serviceAccount);
        }
    }
}
