package com.botree.admin.fcm;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.InputStream;

@Slf4j
@Configuration
public class FirebaseConfig {

    @Value("${fcm.credentials-path:classpath:firebase-service-account.json}")
    private String credentialsPath;

    private final ResourceLoader resourceLoader;

    public FirebaseConfig(ResourceLoader rl) { this.resourceLoader = rl; }

    @PostConstruct
    public void init() {
        try {
            if (!FirebaseApp.getApps().isEmpty()) return;
            Resource r = resourceLoader.getResource(credentialsPath);
            if (!r.exists()) {
                log.warn("FCM credentials not found at {} — FCM channel disabled", credentialsPath);
                return;
            }
            try (InputStream is = r.getInputStream()) {
                FirebaseOptions opts = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(is)).build();
                FirebaseApp.initializeApp(opts);
                log.info("Firebase initialized");
            }
        } catch (Exception e) {
            log.warn("Firebase init failed: {}", e.getMessage());
        }
    }
}
