package com.inspline.be2backend.controller;

import com.inspline.be2backend.dto.PatientDto;
import com.inspline.be2backend.service.PatientService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.ExecutionException;

@RestController
@RequestMapping("/patients")
public class PatientController {

    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    @GetMapping
    public ResponseEntity<List<PatientDto>> getAll() throws ExecutionException, InterruptedException {
        return ResponseEntity.ok(patientService.getAllPatients());
    }

    @GetMapping("/{id}")
    public ResponseEntity<PatientDto> getById(@PathVariable String id)
            throws ExecutionException, InterruptedException {
        PatientDto patient = patientService.getPatientById(id);
        if (patient == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(patient);
    }

    @PostMapping
    public ResponseEntity<PatientDto> create(@RequestBody PatientDto patient)
            throws ExecutionException, InterruptedException {
        return ResponseEntity.status(201).body(patientService.createPatient(patient));
    }
}
