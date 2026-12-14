package com.airella.hrm.tools.admin;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
public class ResendHrCredentialsTool implements HrmTool {

    private final HrmApiClient api;

    public ResendHrCredentialsTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "resend_hr_credentials";
    }

    @Override
    public String description() {
        return "Resends temporary HR Manager login credentials for an approved company. "
                + "Requires administrator confirmation. Use a company ID or exact company name.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.ACTION;
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ADMIN");
    }

    @Override
    public String inputSchema() {
        return """
                {
                  "type": "object",
                  "properties": {
                    "companyId": {
                      "type": "integer",
                      "description": "The ID of the approved company."
                    },
                    "companyName": {
                      "type": "string",
                      "description": "The exact registered name of the approved company."
                    }
                  },
                  "oneOf": [
                    { "required": ["companyId"] },
                    { "required": ["companyName"] }
                  ]
                }
                """;
    }

    @Override
    public void validateArgs(Map<String, Object> args) {
        Object rawId = args.get("companyId");
        Object rawName = args.get("companyName");

        boolean hasId = rawId != null && !rawId.toString().isBlank();
        boolean hasName = rawName != null && !rawName.toString().isBlank();

        if (hasId == hasName) {
            throw new IllegalArgumentException(
                    "Provide either a company ID or an exact company name, not both."
            );
        }

        if (hasId) {
            try {
                if (Long.parseLong(rawId.toString()) <= 0) {
                    throw new IllegalArgumentException(
                            "Company ID must be a positive number."
                    );
                }
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(
                        "Company ID must be a valid number."
                );
            }
        }
    }

    @Override
    public String confirmationSummary(
            UserContext user,
            Map<String, Object> args
    ) {
        JsonNode company = findCompany(user, args);

        long id = company.path("id").asLong();
        String name = company.path("companyName").asText("Unknown company");
        String email = company.path("email").asText("Unknown email");
        String status = company.path("status").asText("Unknown");

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "The company record does not contain a valid ID."
            );
        }

        if (!"APPROVED".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException(
                    "HR credentials can only be resent for approved companies. "
                            + name + " currently has status: " + status + "."
            );
        }

        return "Are you sure you want to resend the temporary HR Manager "
                + "login credentials for " + name
                + " (Company ID: " + id + ")?"
                + " Company email: " + email
                + ". Current status: " + status + ".";
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        JsonNode company = findCompany(user, args);

        long id = company.path("id").asLong();
        String name = company.path("companyName").asText("Company");
        String status = company.path("status").asText("");

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "The company record does not contain a valid ID."
            );
        }

        if (!"APPROVED".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException(
                    "HR credentials can only be resent for approved companies."
            );
        }

        JsonNode response = api.post(
                Service.ADMIN,
                "/api/admin/companies/" + id + "/resend-credentials",
                null,
                user
        );

        String message = response == null
                ? ""
                : response.path("message").asText("");

        if (message.isBlank()) {
            message = "The request to resend HR Manager credentials for "
                    + name + " (Company ID: " + id
                    + ") was completed successfully.";
        }

        return ToolResult.text(message);
    }

    private JsonNode findCompany(
            UserContext user,
            Map<String, Object> args
    ) {
        Object rawId = args.get("companyId");

        if (rawId != null && !rawId.toString().isBlank()) {
            long id = Long.parseLong(rawId.toString());

            JsonNode response = api.get(
                    Service.ADMIN,
                    "/api/admin/companies/" + id,
                    user
            );

            return unwrapCompany(response, id);
        }

        String companyName = args.get("companyName").toString().trim();

        JsonNode response = api.get(
                Service.ADMIN,
                "/api/admin/companies",
                user
        );

        JsonNode companies = response == null
                ? null
                : response.isArray() ? response : response.path("data");

        if (companies == null || !companies.isArray()) {
            throw new IllegalStateException(
                    "Could not retrieve the registered companies."
            );
        }

        JsonNode matchedCompany = null;

        for (JsonNode company : companies) {
            String registeredName = company.path("companyName").asText("");

            if (registeredName.equalsIgnoreCase(companyName)) {
                if (matchedCompany != null) {
                    throw new IllegalArgumentException(
                            "Multiple companies have that name. Please provide the company ID."
                    );
                }

                matchedCompany = company;
            }
        }

        if (matchedCompany == null) {
            throw new IllegalArgumentException(
                    "No company was found with the name '" + companyName + "'."
            );
        }

        long id = matchedCompany.path("id").asLong();

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "The company record does not contain a valid ID."
            );
        }

        JsonNode detailsResponse = api.get(
                Service.ADMIN,
                "/api/admin/companies/" + id,
                user
        );

        return unwrapCompany(detailsResponse, id);
    }

    private JsonNode unwrapCompany(JsonNode response, long id) {
        if (response == null || response.isNull()) {
            throw new IllegalArgumentException(
                    "No company was found with ID " + id + "."
            );
        }

        JsonNode company = response.path("data");

        if (company.isMissingNode() || company.isNull()) {
            if (response.has("companyName")) {
                company = response;
            } else {
                throw new IllegalArgumentException(
                        "No company was found with ID " + id + "."
                );
            }
        }

        return company;
    }
}
