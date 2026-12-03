package com.airella.hrm.security;

/** The logged-in user, built ONLY from the verified JWT (never from the request body). */
public record UserContext(String jwt, Long userId, String email, String role) {
    public boolean hasRole(String... roles) {
        for (String r : roles) if (r.equalsIgnoreCase(role)) return true;
        return false;
    }
}