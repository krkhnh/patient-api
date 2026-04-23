package dev.krkhnh.patientapi.controller;

import dev.krkhnh.patientapi.dto.PatientDto;
import dev.krkhnh.patientapi.service.PatientService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.ExecutionException;

@RestController
@RequestMapping("/patients")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService patientService;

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
