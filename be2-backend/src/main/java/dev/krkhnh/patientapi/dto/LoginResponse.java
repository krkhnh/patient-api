package dev.krkhnh.patientapi.dto;

public record LoginResponse(String token, String tokenType, long expiresIn) {}
