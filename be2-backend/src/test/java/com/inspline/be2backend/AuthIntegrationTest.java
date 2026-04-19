package com.inspline.be2backend;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    Firestore firestore;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void stubFirestore() throws Exception {
        // Stub /patients to return empty list so auth tests can reach 200 without NPE
        QuerySnapshot emptySnapshot = mock(QuerySnapshot.class);
        when(emptySnapshot.getDocuments()).thenReturn(List.of());
        CollectionReference col = mock(CollectionReference.class);
        when(firestore.collection("patients")).thenReturn(col);
        when(col.get()).thenReturn(ApiFutures.immediateFuture(emptySnapshot));
    }

    @Test
    void login_validCredentials_returnsJwt() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void login_invalidCredentials_returns401() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_noToken_returns401() throws Exception {
        mockMvc.perform(get("/patients"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_tamperedToken_returns403() throws Exception {
        mockMvc.perform(get("/patients")
                        .header("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.TAMPERED.signature"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Token invalid"));
    }

    @Test
    void protectedEndpoint_expiredToken_returns401() throws Exception {
        String expiredToken = buildExpiredToken();

        mockMvc.perform(get("/patients")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Token expired"));
    }

    @Test
    void protectedEndpoint_validToken_returns200() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        String body = loginResult.getResponse().getContentAsString();
        String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/patients")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    // Generates a real JWT signed with the test secret but with expiration in the past
    private String buildExpiredToken() {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject("admin")
                .issuedAt(new Date(1000))
                .expiration(new Date(1000)) // epoch ms 1 — always in the past
                .signWith(key)
                .compact();
    }
}
