package com.airella.hrm.config;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Date;

@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private long jwtExpiration;

    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes());
    }

    public String generateToken(Authentication authentication) {
        return generateToken(authentication, null);
    }

    /**
     * Generates a token that also carries the user's id (employees.id in hrm_db_user)
     * as the "userId" claim, so other services can key their own data by it.
     */
        public String generateToken(Authentication authentication, Long userId) {
        return generateToken(authentication, userId, null);
    }

    /**
     * Same as above, and also carries the user's company id as the "companyId" claim,
     * so other services (for example the chatbot's document search) can keep companies apart.
     * A null companyId leaves the claim out.
     */
    public String generateToken(Authentication authentication, Long userId, Long companyId) {
        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpiration);
        String role = authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .findFirst()
            .map(authority -> authority.startsWith("ROLE_") ? authority.substring(5) : authority)
            .orElse(null);
        
        System.out.println("[JWT_GEN] Generating token for: " + userDetails.getUsername());
        System.out.println("[JWT_GEN] User authorities: " + authentication.getAuthorities());
        System.out.println("[JWT_GEN] Extracted role: " + role);

        String token = Jwts.builder()
                .setSubject(userDetails.getUsername())
            .claim("role", role)
                .claim("userId", userId)
                                .claim("userId", userId)
                .claim("companyId", companyId)
                .setIssuedAt(now)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
        
        System.out.println("[JWT_GEN] Token created with role claim: " + (role != null ? "YES (" + role + ")" : "NO"));
        return token;
    }

    public String generateTokenFromEmail(String email) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpiration);

        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    public String getEmailFromToken(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        return claims.getSubject();
    }

    public String getRoleFromToken(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        return claims.get("role", String.class);
    }

    public boolean validateToken(String authToken) {
        try {
            Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(authToken);
            return true;
        } catch (MalformedJwtException ex) {
            System.err.println("Invalid JWT token");
        } catch (ExpiredJwtException ex) {
            System.err.println("Expired JWT token");
        } catch (UnsupportedJwtException ex) {
            System.err.println("Unsupported JWT token");
        } catch (IllegalArgumentException ex) {
            System.err.println("JWT claims string is empty");
        }
        return false;
    }
}
