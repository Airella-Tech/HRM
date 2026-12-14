package com.airella.hrm.tools.admin;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

@Component
public class RejectCompanyTool implements HrmTool {

    private final HrmApiClient api;

    public RejectCompanyTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "reject_company";
    }

    @Override
    public String description() {
        return "Rejects one pending registered company using its company ID or exact company name. "
                + "Requires a rejection reason and administrator confirmation.";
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
                      "description": "ID of the company to reject."
                    },
                    "companyName": {
                      "type": "string",
                      "description": "Exact registered company name."
                    },
                    "reason": {
                      "type": "string",
                      "description": "Reason for rejecting the company."
                    }
                  },
                  "required": ["reason"],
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
        Object rawReason = args.get("reason");

        boolean hasId = rawId != null && !rawId.toString().isBlank();
        boolean hasName = rawName != null && !rawName.toString().isBlank();

        if (hasId == hasName) {
            throw new IllegalArgumentException(
                    "Provide either a company ID or company name, not both."
            );
        }

        if (rawReason == null || rawReason.toString().isBlank()) {
            throw new IllegalArgumentException(
                    "Please provide a reason for rejecting the company."
            );
        }

        if (hasId) {
            try {
                if (Long.parseLong(rawId.toString()) <= 0) {
                    throw new IllegalArgumentException("Company ID must be positive.");
                }
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Company ID must be a valid number.");
            }
        }
    }

    @Override
    public String confirmationSummary(UserContext user, Map<String, Object> args) {
        JsonNode company = findCompany(user, args);
        long id = company.path("id").asLong();
        String name = company.path("companyName").asText("Unknown company");
        String status = company.path("status").asText("Unknown");
        String reason = args.get("reason").toString().trim();

        if (id <= 0) {
            throw new IllegalArgumentException("Invalid company ID.");
        }

        if ("REJECTED".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException(name + " is already rejected.");
        }

        return "Are you sure you want to reject " + name
                + " (Company ID: " + id + ")? Current status: " + status
                + ". Reason: " + reason;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        JsonNode company = findCompany(user, args);
        long id = company.path("id").asLong();
        String name = company.path("companyName").asText("Company");
        String reason = URLEncoder.encode(
                args.get("reason").toString().trim(),
                StandardCharsets.UTF_8
        );

        JsonNode response = api.post(
                Service.ADMIN,
                "/api/admin/companies/" + id + "/reject?reason=" + reason,
                null,
                user
        );

        String message = response == null ? "" : response.path("message").asText("");

        if (message.isBlank()) {
            message = name + " (Company ID: " + id + ") has been rejected.";
        }

        return ToolResult.text(message);
    }

    private JsonNode findCompany(UserContext user, Map<String, Object> args) {
        Object rawId = args.get("companyId");

        if (rawId != null && !rawId.toString().isBlank()) {
            long id = Long.parseLong(rawId.toString());
            return unwrapCompany(
                    api.get(Service.ADMIN, "/api/admin/companies/" + id, user),
                    id
            );
        }

        String companyName = args.get("companyName").toString().trim();

        JsonNode response = api.get(Service.ADMIN, "/api/admin/companies", user);
        JsonNode companies = response == null
                ? null
                : response.isArray() ? response : response.path("data");

        if (companies == null || !companies.isArray()) {
            throw new IllegalStateException("Could not retrieve registered companies.");
        }

        JsonNode matched = null;

        for (JsonNode company : companies) {
            if (company.path("companyName").asText("").equalsIgnoreCase(companyName)) {
                if (matched != null) {
                    throw new IllegalArgumentException(
                            "Multiple companies have that name. Please provide the company ID."
                    );
                }
                matched = company;
            }
        }

        if (matched == null) {
            throw new IllegalArgumentException(
                    "No company was found with the name '" + companyName + "'."
            );
        }

        long id = matched.path("id").asLong();

        return unwrapCompany(
                api.get(Service.ADMIN, "/api/admin/companies/" + id, user),
                id
        );
    }

    private JsonNode unwrapCompany(JsonNode response, long id) {
        if (response == null || response.isNull()) {
            throw new IllegalArgumentException("No company was found with ID " + id + ".");
        }

        JsonNode company = response.path("data");

        if (company.isMissingNode() || company.isNull()) {
            if (response.has("companyName")) {
                company = response;
            } else {
                throw new IllegalArgumentException("No company was found with ID " + id + ".");
            }
        }

        return company;
    }
}
