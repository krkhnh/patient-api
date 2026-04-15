package com.inspline.be2backend.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

@Service
public class AuthService {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration-ms}")
    private long expirationMs;

    // Hardcoded test credentials — dummy data acceptable per exam scope
    // TODO replace with real credentials if deemed necessary
    private static final Map<String, String> USERS = Map.of(
            "admin", "password123",
            "doctor", "secret456"
    );

    public String authenticate(String username, String password) {
        if (!USERS.containsKey(username) || !USERS.get(username).equals(password)) {
            return null;
        }
        return generateToken(username);
    }

    private String generateToken(String subject) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(subject)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(key)
                .compact();
    }

    public String validateAndExtractUsername(String token) {
        // Throws ExpiredJwtException (→ 401) or JwtException (→ 403) on invalid tokens
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
}
