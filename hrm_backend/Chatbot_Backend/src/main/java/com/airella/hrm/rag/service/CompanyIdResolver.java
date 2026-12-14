package com.airella.hrm.rag.service;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * Reads the optional "companyId" claim of the user's JWT. The token was already verified by
 * JwtAuthenticationFilter, so only the payload is decoded here. UserContext is left unchanged.
 * Returns null when the token has no company claim (single-company setup).
 */
@Component
public class CompanyIdResolver {

    private final ObjectMapper mapper = new ObjectMapper();

    public Long resolve(UserContext user) {
        if (user == null || user.jwt() == null) return null;
        try {
            String[] parts = user.jwt().split("\\.");
            if (parts.length < 2) return null;
            JsonNode claims = mapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
            JsonNode node = claims.get("companyId");
            if (node == null || node.isNull()) return null;
            if (node.isNumber()) return node.asLong();
            String text = node.asText("").trim();
            return text.isEmpty() ? null : Long.parseLong(text);
        } catch (Exception ex) {
            return null;
        }
    }
}
