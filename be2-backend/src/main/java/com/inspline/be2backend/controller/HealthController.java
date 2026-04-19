package com.inspline.be2backend.controller;

import com.inspline.be2backend.dto.HealthResponse;
import com.inspline.be2backend.service.HealthService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Slf4j
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        if (healthService.isShuttingDown()) {
            return ResponseEntity.status(503)
                    .body(new HealthResponse("shutting_down", "draining", healthService.getUptimeSeconds()));
        }
        boolean dbOk = healthService.isDbConnected();
        return ResponseEntity.status(dbOk ? 200 : 503)
                .body(new HealthResponse(
                        dbOk ? "healthy" : "unhealthy",
                        dbOk ? "connected" : "disconnected",
                        healthService.getUptimeSeconds()
                ));
    }

    // 12F-IX: simulates a long-running request for graceful shutdown demo
    @GetMapping("/slow")
    public ResponseEntity<String> slow(@RequestParam(defaultValue = "10") int delay)
            throws InterruptedException {
        log.info("Received slow request with delay {}", delay);
        int capped = Math.min(delay, 30);
        Thread.sleep(capped * 1000L);
        log.info("Finished slow request after delay {}", delay);
        return ResponseEntity.ok("Completed after " + capped + "s");
    }
}
