package com.airella.hrm.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET =
            "hrm-dev-secret-key-change-this-in-production-must-be-at-least-256-bits-long-for-hs256";

    private JwtService service;

    @BeforeEach
    void setUp() {
        service = new JwtService();
        ReflectionTestUtils.setField(service, "secret", SECRET);
    }

    private String token(String secret, String role, long expiresInMs) {
        var builder = Jwts.builder()
                .setSubject("hr@test.com")
                .claim("userId", 7)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + expiresInMs));
        if (role != null) builder.claim("role", role);
        return builder.signWith(Keys.hmacShaKeyFor(secret.getBytes()), SignatureAlgorithm.HS256).compact();
    }

    @Test
    void validTokenGivesUserContext() {
        Optional<UserContext> user = service.parse(token(SECRET, "HR_MANAGER", 60_000));
        assertTrue(user.isPresent());
        assertEquals("HR_MANAGER", user.get().role());
        assertEquals(7L, user.get().userId());
        assertEquals("hr@test.com", user.get().email());
    }

    @Test
    void rolePrefixIsRemoved() {
        assertEquals("EMPLOYEE", service.parse(token(SECRET, "ROLE_EMPLOYEE", 60_000)).get().role());
    }

    @Test
    void expiredTokenIsRejected() {
        assertTrue(service.parse(token(SECRET, "HR_MANAGER", -60_000)).isEmpty());
    }

    @Test
    void tokenSignedWithWrongSecretIsRejected() {
        String other = "another-secret-key-that-is-also-long-enough-for-hs256-signing-0123456789";
        assertTrue(service.parse(token(other, "HR_MANAGER", 60_000)).isEmpty());
    }

    @Test
    void tokenWithoutRoleIsRejected() {
        assertTrue(service.parse(token(SECRET, null, 60_000)).isEmpty());
    }

    @Test
    void garbageIsRejected() {
        assertTrue(service.parse("not-a-jwt").isEmpty());
    }
}