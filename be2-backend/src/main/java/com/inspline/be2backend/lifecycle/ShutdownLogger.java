package com.inspline.be2backend.lifecycle;

import com.google.cloud.firestore.Firestore;
import com.inspline.be2backend.filter.ActiveRequestCounter;
import com.inspline.be2backend.service.HealthService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class ShutdownLogger implements ApplicationListener<ContextClosedEvent> {

    private final HealthService healthService;
    private final ActiveRequestCounter counter;
    private final Firestore firestore;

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
