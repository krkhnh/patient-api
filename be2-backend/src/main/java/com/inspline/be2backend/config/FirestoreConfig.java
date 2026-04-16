package com.inspline.be2backend.config;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class FirestoreConfig {

    @Value("${gcp.project-id}")
    private String projectId;

    @Value("${gcp.firestore-db:(default)}")
    private String databaseId;

    @Bean
    public Firestore firestore() throws IOException {
        // Uses Application Default Credentials:
        // - Cloud Run: automatic via attached service account
        // - Local dev: set GOOGLE_APPLICATION_CREDENTIALS to service account key JSON path
        //              or set FIRESTORE_EMULATOR_HOST=127.0.0.1:8090 for the emulator
        return FirestoreOptions.getDefaultInstance().toBuilder()
                .setProjectId(projectId)
                .setDatabaseId(databaseId)
                .build()
                .getService();
    }
}
