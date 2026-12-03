package com.airella.hrm.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Optional;

/** Validates JWTs issued by User_Backend (same secret as the other services). */
@Component
public class JwtService {

    @Value("${jwt.secret}")
    private String secret;

    private Key key() { return Keys.hmacShaKeyFor(secret.getBytes()); }

    public Optional<UserContext> parse(String token) {
        try {
            Claims claims = Jwts.parserBuilder().setSigningKey(key()).build()
                    .parseClaimsJws(token).getBody();

            String role = claims.get("role", String.class);
            if (role == null || role.isBlank()) return Optional.empty();
            if (role.startsWith("ROLE_")) role = role.substring(5);

            Object raw = claims.get("userId");
            Long userId = null;
            if (raw instanceof Number n) userId = n.longValue();
            else if (raw != null) userId = Long.parseLong(raw.toString().trim());

            return Optional.of(new UserContext(token, userId, claims.getSubject(), role));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}