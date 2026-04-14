package com.inspline.be2backend.service;

import com.google.cloud.firestore.Firestore;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class HealthService {

    private final Firestore firestore;
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final long startTime = System.currentTimeMillis();

    public HealthService(Firestore firestore) {
        this.firestore = firestore;
    }

    public void markShuttingDown() {
        shuttingDown.set(true);
    }

    public boolean isShuttingDown() {
        return shuttingDown.get();
    }

    public boolean isDbConnected() {
        try {
            firestore.listCollections().iterator();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public long getUptimeSeconds() {
        return (System.currentTimeMillis() - startTime) / 1000;
    }
}
