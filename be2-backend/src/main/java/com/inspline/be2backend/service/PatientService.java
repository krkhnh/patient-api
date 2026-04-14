package com.inspline.be2backend.service;

import com.google.cloud.firestore.Firestore;
import com.inspline.be2backend.dto.PatientDto;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

@Service
public class PatientService {

    private final Firestore firestore;
    private static final String COLLECTION = "patients";

    public PatientService(Firestore firestore) {
        this.firestore = firestore;
    }

    public List<PatientDto> getAllPatients() throws ExecutionException, InterruptedException {
        return firestore.collection(COLLECTION)
                .get().get()
                .getDocuments()
                .stream()
                .map(doc -> new PatientDto(
                        doc.getId(),
                        doc.getString("name"),
                        ((Long) doc.get("age")).intValue(),
                        doc.getString("diagnosis")
                ))
                .toList();
    }

    public PatientDto getPatientById(String id) throws ExecutionException, InterruptedException {
        var doc = firestore.collection(COLLECTION).document(id).get().get();
        if (!doc.exists()) return null;
        return new PatientDto(
                doc.getId(),
                doc.getString("name"),
                ((Long) doc.get("age")).intValue(),
                doc.getString("diagnosis")
        );
    }

    public PatientDto createPatient(PatientDto patient) throws ExecutionException, InterruptedException {
        String id = UUID.randomUUID().toString();
        firestore.collection(COLLECTION).document(id).set(Map.of(
                "name", patient.name(),
                "age", patient.age(),
                "diagnosis", patient.diagnosis()
        )).get();
        return new PatientDto(id, patient.name(), patient.age(), patient.diagnosis());
    }
}
