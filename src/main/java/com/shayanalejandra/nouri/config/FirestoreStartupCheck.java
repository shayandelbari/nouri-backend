package com.shayanalejandra.nouri.config;

import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.google.cloud.firestore.Firestore;

/**
 * Read-only ping at startup: confirms the key is valid and the Firestore database exists.
 * Turn off with firebase.startup-check=false.
 */
@Component
@ConditionalOnProperty(prefix = "firebase", name = "startup-check", havingValue = "true", matchIfMissing = true)
public class FirestoreStartupCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirestoreStartupCheck.class);

    private final Firestore firestore;

    public FirestoreStartupCheck(Firestore firestore) {
        this.firestore = firestore;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Any successful read proves auth + database; the document doesn't need to exist.
        boolean exists = firestore.collection("_health").document("ping")
                .get().get(10, TimeUnit.SECONDS).exists();
        log.info("Firestore connected (project '{}', ping doc exists: {})",
                firestore.getOptions().getProjectId(), exists);
    }
}
