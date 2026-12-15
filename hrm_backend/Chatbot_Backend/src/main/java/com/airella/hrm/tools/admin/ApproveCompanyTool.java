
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
public class ApproveCompanyTool implements HrmTool {

    private final HrmApiClient api;

    public ApproveCompanyTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "approve_company";
    }

    @Override
    public String description() {
        return "Approves one registered company using its company ID or exact company name. "
                + "Always asks the administrator for confirmation before approving. "
                + "Use list_companies or get_company_details to identify the company.";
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
                      "description": "The ID of the company to approve."
                    },
                    "companyName": {
                      "type": "string",
                      "description": "The exact registered name of the company to approve."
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
                    "Provide either a company ID or a company name, not both."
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
        String status = company.path("status").asText("Unknown");

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "The company record does not contain a valid ID."
            );
        }

        if ("APPROVED".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException(
                    name + " is already approved."
            );
        }

        return "Are you sure you want to approve " + name
                + " (Company ID: " + id + ")? Current status: " + status + ".";
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        JsonNode company = findCompany(user, args);

        long id = company.path("id").asLong();
        String name = company.path("companyName").asText("Company");

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "The company record does not contain a valid ID."
            );
        }

        JsonNode response = api.post(
                Service.ADMIN,
                "/api/admin/companies/" + id + "/approve",
                null,
                user
        );

        String message = response == null
                ? ""
                : response.path("message").asText("");

        if (message.isBlank()) {
            message = name + " (Company ID: " + id
                    + ") has been approved successfully.";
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
