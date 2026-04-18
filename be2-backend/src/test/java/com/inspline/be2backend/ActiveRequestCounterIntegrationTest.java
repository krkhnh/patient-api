package com.inspline.be2backend;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.google.cloud.firestore.Firestore;
import com.inspline.be2backend.filter.ActiveRequestCounter;
import com.inspline.be2backend.lifecycle.ShutdownLogger;
import com.inspline.be2backend.service.HealthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ActiveRequestCounterIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ActiveRequestCounter counter;

    @Autowired
    ShutdownLogger shutdownLogger;

    @Autowired
    HealthService healthService;

    @MockitoBean
    Firestore firestore;

    @AfterEach
    void resetShutdownFlag() throws Exception {
        Field field = HealthService.class.getDeclaredField("shuttingDown");
        field.setAccessible(true);
        ((AtomicBoolean) field.get(healthService)).set(false);
    }

    private Future<String> slowRequest(ExecutorService executor, int delaySeconds) {
        RestClient client = RestClient.create("http://localhost:" + port);
        return executor.submit(() ->
            client.get().uri("/slow?delay=" + delaySeconds).retrieve().body(String.class));
    }

    @Test
    void counter_isOneWhileSingleSlowRequestInFlight() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<String> future = slowRequest(executor, 2);

        Thread.sleep(300);
        assertThat(counter.get()).isEqualTo(1);

        assertThat(future.get(5, TimeUnit.SECONDS)).isEqualTo("Completed after 2s");
        assertThat(counter.get()).isEqualTo(0);

        executor.shutdown();
    }

    @Test
    void counter_tracksMultipleConcurrentRequests() throws Exception {
        int n = 3;
        ExecutorService executor = Executors.newFixedThreadPool(n);
        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            futures.add(slowRequest(executor, 2));
        }

        Thread.sleep(300);
        assertThat(counter.get()).isEqualTo(n);

        for (Future<String> f : futures) {
            assertThat(f.get(5, TimeUnit.SECONDS)).isEqualTo("Completed after 2s");
        }
        assertThat(counter.get()).isEqualTo(0);

        executor.shutdown();
    }

    @Test
    void shutdownLog_reports4DrainingConnections() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(ShutdownLogger.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        int n = 4;
        ExecutorService executor = Executors.newFixedThreadPool(n);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            futures.add(slowRequest(executor, 2));
        }

        Thread.sleep(300);
        assertThat(counter.get()).isEqualTo(n);

        shutdownLogger.onApplicationEvent(mock(ContextClosedEvent.class));

        assertThat(appender.list)
                .anyMatch(e -> e.getFormattedMessage().contains("Draining 4 connections"));

        for (Future<String> f : futures) {
            f.get(5, TimeUnit.SECONDS);
        }
        logger.detachAppender(appender);
        executor.shutdown();
    }

    @Test
    void onContextClosed_marksShuttingDown() {
        shutdownLogger.onApplicationEvent(mock(ContextClosedEvent.class));
        assertThat(healthService.isShuttingDown()).isTrue();
    }

    @Test
    void onShutdown_closesFirestore() throws Exception {
        shutdownLogger.onShutdown();
        verify(firestore).close();
    }

    @Test
    void onShutdown_firestoreCloseError_doesNotPropagate() throws Exception {
        doThrow(new RuntimeException("gRPC close error")).when(firestore).close();
        assertDoesNotThrow(() -> shutdownLogger.onShutdown());
    }
}
