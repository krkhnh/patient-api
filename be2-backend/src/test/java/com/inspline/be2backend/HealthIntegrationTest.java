package com.inspline.be2backend;

import com.google.cloud.firestore.Firestore;
import com.inspline.be2backend.service.HealthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class HealthIntegrationTest {

    @Autowired
    MockMvc mockMvc;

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

    @Test
    void health_normalOperation_dbConnected_returns200() throws Exception {
        when(firestore.listCollections()).thenReturn(java.util.Collections::emptyIterator);

        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("healthy"))
                .andExpect(jsonPath("$.db").value("connected"))
                .andExpect(jsonPath("$.uptime").isNumber());
    }

    @Test
    void health_dbDisconnected_returns503() throws Exception {
        when(firestore.listCollections()).thenThrow(new RuntimeException("DB unavailable"));

        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("unhealthy"))
                .andExpect(jsonPath("$.db").value("disconnected"))
                .andExpect(jsonPath("$.uptime").isNumber());
    }

    @Test
    void health_duringShutdown_returns503() throws Exception {
        healthService.markShuttingDown();

        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("shutting_down"))
                .andExpect(jsonPath("$.db").value("draining"));
    }

    @Test
    void slow_completesAfterDelay() throws Exception {
        mockMvc.perform(get("/slow?delay=1"))
                .andExpect(status().isOk())
                .andExpect(content().string("Completed after 1s"));
    }

    @Test
    void slow_delayIsCappedAt30s() throws Exception {
        mockMvc.perform(get("/slow?delay=100"))
                .andExpect(status().isOk())
                .andExpect(content().string("Completed after 30s"));
    }
}
