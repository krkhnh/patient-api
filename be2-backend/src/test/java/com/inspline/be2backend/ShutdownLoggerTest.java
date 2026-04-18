package com.inspline.be2backend;

import com.google.cloud.firestore.Firestore;
import com.inspline.be2backend.filter.ActiveRequestCounter;
import com.inspline.be2backend.lifecycle.ShutdownLogger;
import com.inspline.be2backend.service.HealthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.event.ContextClosedEvent;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShutdownLoggerTest {

    @Mock HealthService healthService;
    @Mock ActiveRequestCounter counter;
    @Mock Firestore firestore;

    ShutdownLogger shutdownLogger;

    @BeforeEach
    void setup() {
        shutdownLogger = new ShutdownLogger(healthService, counter, firestore);
    }

    @Test
    void onContextClosed_marksShuttingDownAndReadsActiveCount() {
        when(counter.get()).thenReturn(3);
        shutdownLogger.onApplicationEvent(mock(ContextClosedEvent.class));
        verify(healthService).markShuttingDown();
        verify(counter).get();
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
