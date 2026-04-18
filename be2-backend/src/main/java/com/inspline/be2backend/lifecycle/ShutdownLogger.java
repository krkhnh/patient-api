package com.inspline.be2backend.lifecycle;

import com.google.cloud.firestore.Firestore;
import com.inspline.be2backend.filter.ActiveRequestCounter;
import com.inspline.be2backend.service.HealthService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.stereotype.Component;

@Component
public class ShutdownLogger implements ApplicationListener<ContextClosedEvent> {

    private static final Logger log = LoggerFactory.getLogger(ShutdownLogger.class);

    private final HealthService healthService;
    private final ActiveRequestCounter counter;
    private final Firestore firestore;

    public ShutdownLogger(HealthService healthService, ActiveRequestCounter counter, Firestore firestore) {
        this.healthService = healthService;
        this.counter = counter;
        this.firestore = firestore;
    }

    // Fires before graceful drain — marks health 503 so load balancer stops routing
    @Override
    public void onApplicationEvent(ContextClosedEvent event) {
        healthService.markShuttingDown();
        log.info("[SHUTDOWN] Shutdown initiated");
        log.info("[SHUTDOWN] Draining {} connections", counter.get());
    }

    // Fires after graceful drain completes — clean up resources
    @PreDestroy
    public void onShutdown() {
        try {
            firestore.close();
        } catch (Exception e) {
            log.warn("[SHUTDOWN] Error closing Firestore: {}", e.getMessage());
        }
        log.info("[SHUTDOWN] Closed");
    }
}
