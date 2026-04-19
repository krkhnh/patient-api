package com.inspline.be2backend;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import com.inspline.be2backend.lifecycle.ShutdownLogger;
import com.inspline.be2backend.service.HealthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Dedicated integration tests that verify each testable job assignment requirement.
 * Each test is labelled with the requirement number from the BE-2 spec.
 */
@SpringBootTest
@AutoConfigureMockMvc
class Be2RequirementsIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    HealthService healthService;

    @Autowired
    ShutdownLogger shutdownLogger;

    @MockitoBean
    Firestore firestore;

    @BeforeEach
    void stubFirestorePatients() throws Exception {
        QuerySnapshot emptySnapshot = mock(QuerySnapshot.class);
        when(emptySnapshot.getDocuments()).thenReturn(List.of());
        CollectionReference col = mock(CollectionReference.class);
        when(firestore.collection("patients")).thenReturn(col);
        when(col.get()).thenReturn(ApiFutures.immediateFuture(emptySnapshot));
    }

    @AfterEach
    void resetShutdownFlag() throws Exception {
        Field field = HealthService.class.getDeclaredField("shuttingDown");
        field.setAccessible(true);
        ((AtomicBoolean) field.get(healthService)).set(false);
    }

    // =========================================================================
    // REQ 2 — JWT Stateless Auth (12F-VI)
    // =========================================================================

    @Test
    void req2_secondUserCredentials_doctor_returnsJwt() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"doctor\",\"password\":\"secret456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    void req2_loginResponse_setsNoSessionCookie() throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpServletResponse response = result.getResponse();
        assertThat(response.getCookies()).isEmpty();
    }

    @Test
    void req2_allThreePatientEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/patients")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/patients/any-id")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/patients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"age\":1,\"diagnosis\":\"y\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void req2_tokenIsStateless_noSessionBetweenRequests() throws Exception {
        // Obtain token from first login
        MvcResult login1 = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"password123\"}"))
                .andReturn();
        String token1 = extractToken(login1.getResponse().getContentAsString());

        // Obtain a second token (simulates second client) — both should be independently valid
        MvcResult login2 = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"doctor\",\"password\":\"secret456\"}"))
                .andReturn();
        String token2 = extractToken(login2.getResponse().getContentAsString());

        // Both tokens are independently valid — no shared server-side session needed
        mockMvc.perform(get("/patients").header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk());
        mockMvc.perform(get("/patients").header("Authorization", "Bearer " + token2))
                .andExpect(status().isOk());
    }

    // =========================================================================
    // REQ 4 — Graceful Shutdown (12F-IX)
    // =========================================================================

    @Test
    void req4_shutdown_logsFullSequence_initiatedThenDrainingThenClosed() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(ShutdownLogger.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        shutdownLogger.onApplicationEvent(mock(ContextClosedEvent.class));
        shutdownLogger.onShutdown();

        List<String> messages = appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .toList();

        int initiatedIdx = firstIndexContaining(messages, "Shutdown initiated");
        int drainingIdx  = firstIndexContaining(messages, "Draining");
        int closedIdx    = firstIndexContaining(messages, "Closed");

        assertThat(initiatedIdx).as("log must contain 'Shutdown initiated'").isGreaterThanOrEqualTo(0);
        assertThat(drainingIdx).as("'Draining' must follow 'Shutdown initiated'").isGreaterThan(initiatedIdx);
        assertThat(closedIdx).as("'Closed' must follow 'Draining'").isGreaterThan(drainingIdx);

        logger.detachAppender(appender);
    }

    @Test
    void req4_afterShutdownSignal_healthReturns503() throws Exception {
        shutdownLogger.onApplicationEvent(mock(ContextClosedEvent.class));

        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable());
    }

    // =========================================================================
    // REQ 6 — Health Check
    // =========================================================================

    @Test
    void req6_health_dbDown_returns503WithUnhealthyStatus() throws Exception {
        when(firestore.listCollections()).thenThrow(new RuntimeException("simulated DB failure"));

        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("unhealthy"))
                .andExpect(jsonPath("$.db").value("disconnected"));
    }

    @Test
    void req6_health_uptime_isNonNegativeNumber() throws Exception {
        when(firestore.listCollections()).thenReturn(java.util.Collections::emptyIterator);

        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uptime").isNumber())
                .andExpect(jsonPath("$.uptime").value(org.hamcrest.Matchers.greaterThanOrEqualTo(0)));
    }

    @Test
    void req6_health_duringShutdown_responseBodyHasShuttingDownStatus() throws Exception {
        shutdownLogger.onApplicationEvent(mock(ContextClosedEvent.class));

        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("shutting_down"))
                .andExpect(jsonPath("$.db").value("draining"));
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private String extractToken(String json) {
        return json.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private int firstIndexContaining(List<String> messages, String substring) {
        return IntStream.range(0, messages.size())
                .filter(i -> messages.get(i).contains(substring))
                .findFirst()
                .orElse(-1);
    }
}
