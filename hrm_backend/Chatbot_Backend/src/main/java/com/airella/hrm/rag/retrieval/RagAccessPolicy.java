package com.airella.hrm.rag.retrieval;

import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.security.UserContext;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Decides which document scopes a user may search. Uses the verified role from the JWT and the
 * verified chat area, never anything sent by the browser. Unknown or missing input gives no access.
 */
@Component
public class RagAccessPolicy {

    public Set<AccessScope> allowedScopes(UserContext user, String activeArea) {
        if (user == null || activeArea == null || activeArea.isBlank()) {
            return Set.of();
        }

        // Every signed-in user may read general documents.
        EnumSet<AccessScope> scopes = EnumSet.of(AccessScope.ALL_EMPLOYEES);

        switch (activeArea.trim().toUpperCase(Locale.ROOT)) {
            case "HR" -> {
                if (user.hasRole("HR_MANAGER") || user.hasRole("ADMIN")) {
                    scopes.add(AccessScope.HR_ONLY);
                }
            }
            case "ADMIN" -> {
                if (user.hasRole("ADMIN")) {
                    scopes.add(AccessScope.HR_ONLY);
                    scopes.add(AccessScope.ADMIN_ONLY);
                }
            }
            default -> {
                // employee and recruiter areas: general documents only
            }
        }
        return scopes;
    }
}