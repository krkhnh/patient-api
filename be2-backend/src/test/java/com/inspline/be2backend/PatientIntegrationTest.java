package com.inspline.be2backend;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PatientIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    Firestore firestore;

    private String validToken;

    @BeforeEach
    void obtainToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        validToken = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void getPatients_returnsListFromFirestore() throws Exception {
        QuerySnapshot snapshot = mockQuerySnapshot(Map.of(
                "name", "Jane Smith", "age", 30L, "diagnosis", "Root Canal"
        ));
        CollectionReference col = mock(CollectionReference.class);
        when(firestore.collection("patients")).thenReturn(col);
        when(col.get()).thenReturn(ApiFutures.immediateFuture(snapshot));

        mockMvc.perform(get("/patients")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Jane Smith"))
                .andExpect(jsonPath("$[0].age").value(30))
                .andExpect(jsonPath("$[0].diagnosis").value("Root Canal"));
    }

    @Test
    void getPatientById_found_returns200() throws Exception {
        DocumentSnapshot docSnap = mockDocumentSnapshot("doc-123", Map.of(
                "name", "John Doe", "age", 45L, "diagnosis", "Cavity"
        ));
        DocumentReference docRef = mock(DocumentReference.class);
        CollectionReference col = mock(CollectionReference.class);
        when(firestore.collection("patients")).thenReturn(col);
        when(col.document("doc-123")).thenReturn(docRef);
        when(docRef.get()).thenReturn(ApiFutures.immediateFuture(docSnap));

        mockMvc.perform(get("/patients/doc-123")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("doc-123"))
                .andExpect(jsonPath("$.name").value("John Doe"));
    }

    @Test
    void getPatientById_notFound_returns404() throws Exception {
        DocumentSnapshot docSnap = mock(DocumentSnapshot.class);
        when(docSnap.exists()).thenReturn(false);
        DocumentReference docRef = mock(DocumentReference.class);
        CollectionReference col = mock(CollectionReference.class);
        when(firestore.collection("patients")).thenReturn(col);
        when(col.document("missing")).thenReturn(docRef);
        when(docRef.get()).thenReturn(ApiFutures.immediateFuture(docSnap));

        mockMvc.perform(get("/patients/missing")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @SuppressWarnings("unchecked")
    void createPatient_returns201WithId() throws Exception {
        DocumentReference docRef = mock(DocumentReference.class);
        WriteResult writeResult = mock(WriteResult.class);
        CollectionReference col = mock(CollectionReference.class);
        when(firestore.collection("patients")).thenReturn(col);
        when(col.document(anyString())).thenReturn(docRef);
        when(docRef.set(any(Map.class))).thenReturn(ApiFutures.immediateFuture(writeResult));

        mockMvc.perform(post("/patients")
                        .header("Authorization", "Bearer " + validToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":null,\"name\":\"Alice\",\"age\":28,\"diagnosis\":\"Checkup\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.age").value(28));
    }

    private QuerySnapshot mockQuerySnapshot(Map<String, Object> data) {
        QueryDocumentSnapshot doc = mock(QueryDocumentSnapshot.class);
        when(doc.getId()).thenReturn("mock-id");
        when(doc.getString("name")).thenReturn((String) data.get("name"));
        when(doc.get("age")).thenReturn(data.get("age"));
        when(doc.getString("diagnosis")).thenReturn((String) data.get("diagnosis"));
        QuerySnapshot snapshot = mock(QuerySnapshot.class);
        when(snapshot.getDocuments()).thenReturn(List.of(doc));
        return snapshot;
    }

    private DocumentSnapshot mockDocumentSnapshot(String id, Map<String, Object> data) {
        DocumentSnapshot doc = mock(DocumentSnapshot.class);
        when(doc.exists()).thenReturn(true);
        when(doc.getId()).thenReturn(id);
        when(doc.getString("name")).thenReturn((String) data.get("name"));
        when(doc.get("age")).thenReturn(data.get("age"));
        when(doc.getString("diagnosis")).thenReturn((String) data.get("diagnosis"));
        return doc;
    }
}
