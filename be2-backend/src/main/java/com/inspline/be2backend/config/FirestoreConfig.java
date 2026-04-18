package com.inspline.be2backend.config;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.OAuth2Credentials;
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
        FirestoreOptions.Builder builder = FirestoreOptions.newBuilder()
                .setProjectId(projectId)
                .setDatabaseId(databaseId);

        // Emulator ignores credentials — use dummy to avoid ADC lookup failing in Docker
        if (System.getenv("FIRESTORE_EMULATOR_HOST") != null) {
            builder.setCredentials(OAuth2Credentials.create(new AccessToken("emulator", null)));
        }

        return builder.build().getService();
    }
}
