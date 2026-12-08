
package com.airella.hrm.service;

import com.airella.hrm.exception.ActiveAreaVerificationException;
import com.airella.hrm.exception.ConversationAccessDeniedException;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Locale;

@Service
public class ActiveAreaAuthorizationService {

    private final RestClient restClient = RestClient.create();
    private final String recruitmentUrl;

    public ActiveAreaAuthorizationService(
            @Value("${service.recruitment-url}") String recruitmentUrl
    ) {
        this.recruitmentUrl = recruitmentUrl;
    }

    public String authorize(String requestedArea, UserContext user) {

        if (user == null || user.userId() == null) {
            throw new ConversationAccessDeniedException(
                    "Authenticated user identity is missing."
            );
        }

        if (requestedArea == null || requestedArea.isBlank()) {
            throw new ConversationAccessDeniedException(
                    "Active area is required."
            );
        }

        String area = requestedArea.trim().toLowerCase(Locale.ROOT);
        String jwtRole = normalizeRole(user.role());

        switch (area) {

            case "employee":
                return "EMPLOYEE";

            case "hr":
                if ("HR_MANAGER".equals(jwtRole)) {
                    return "HR";
                }
                break;

            case "admin":
                if ("ADMIN".equals(jwtRole)) {
                    return "ADMIN";
                }
                break;

            case "recruiter":
                verifyRecruitmentAccess(user);
                return "RECRUITER";

            default:
                throw new ConversationAccessDeniedException(
                        "Invalid chatbot area."
                );
        }

        throw new ConversationAccessDeniedException(
                "You are not authorized to use this chatbot area."
        );
    }

    private void verifyRecruitmentAccess(UserContext user) {

        try {

            JsonNode response = restClient.get()
                    .uri(recruitmentUrl + "/api/recruitment/roles/my-access")
                    .header("Authorization", "Bearer " + user.jwt())
                    .retrieve()
                    .body(JsonNode.class);

            JsonNode data = response == null
                    ? null
                    : response.path("data");

            boolean success = response != null
                    && response.path("success").asBoolean(false);

            boolean fullAccess = data != null
                    && data.path("fullAccess").asBoolean(false);

            boolean hasRecruitmentAccess = data != null
                    && data.path("hasRecruitmentAccess").asBoolean(false);

            if (!success || (!fullAccess && !hasRecruitmentAccess)) {
                throw new ConversationAccessDeniedException(
                        "You do not have Recruitment access."
                );
            }

        } catch (ConversationAccessDeniedException ex) {

            throw ex;

        } catch (RestClientResponseException ex) {

            if (ex.getStatusCode().value() == 401
                    || ex.getStatusCode().value() == 403) {

                throw new ConversationAccessDeniedException(
                        "You do not have Recruitment access."
                );
            }

            throw new ActiveAreaVerificationException(
                    "Could not verify Recruitment access.",
                    ex
            );

        } catch (RestClientException ex) {

            throw new ActiveAreaVerificationException(
                    "Recruitment service is unavailable.",
                    ex
            );
        }
    }

    private String normalizeRole(String role) {

        if (role == null || role.isBlank()) {
            return "";
        }

        String normalized = role.trim().toUpperCase(Locale.ROOT);

        if (normalized.startsWith("ROLE_")) {
            normalized = normalized.substring(5);
        }

        return normalized;
    }
}
