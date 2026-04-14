package com.inspline.be2backend.lifecycle;

import com.inspline.be2backend.service.HealthService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ShutdownLogger {

    private static final Logger log = LoggerFactory.getLogger(ShutdownLogger.class);

    private final HealthService healthService;

    public ShutdownLogger(HealthService healthService) {
        this.healthService = healthService;
    }

    @PreDestroy
    public void onShutdown() {
        // (a) Stop accepting new requests — health check returns 503 from now
        healthService.markShuttingDown();
        log.info("[SHUTDOWN] SIGTERM received — marking health as 503, stopping new request acceptance");

        // (b) Spring's server.shutdown=graceful drains in-flight requests automatically
        //     timeout configured via spring.lifecycle.timeout-per-shutdown-phase=15s
        log.info("[SHUTDOWN] Draining in-flight requests (max 15s timeout)...");

        // (c) Firestore connection pool closed when FirestoreConfig bean is destroyed
        log.info("[SHUTDOWN] Closing Firestore connections...");

        // (d) Final log entry
        log.info("[SHUTDOWN] Graceful shutdown complete.");
    }
}
