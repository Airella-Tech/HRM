package com.airella.hrm.tools.admin;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.Service;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

@Component
public class SuspendCompanyTool implements HrmTool {

    private final HrmApiClient api;

    public SuspendCompanyTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "suspend_company";
    }

    @Override
    public String description() {
        return "Suspend a registered company. Requires a company ID or exact company name, a reason, and administrator confirmation.";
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
                "companyId": {"type": "integer"},
                "companyName": {"type": "string"},
                "reason": {"type": "string"}
              },
              "required": ["reason"],
              "oneOf": [
                {"required": ["companyId"]},
                {"required": ["companyName"]}
              ]
            }
            """;
    }

    @Override
    public void validateArgs(Map<String, Object> args) {
        boolean hasId = args.get("companyId") != null;
        boolean hasName = args.get("companyName") != null
                && !args.get("companyName").toString().isBlank();

        if (hasId == hasName) {
            throw new IllegalArgumentException(
                    "Provide either a company ID or an exact company name."
            );
        }

        if (hasId) {
            try {
                if (Long.parseLong(args.get("companyId").toString()) <= 0) {
                    throw new IllegalArgumentException("Company ID must be positive.");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid company ID.");
            }
        }

        if (args.get("reason") == null
                || args.get("reason").toString().isBlank()) {
            throw new IllegalArgumentException("A suspension reason is required.");
        }
    }

    @Override
    public String confirmationSummary(UserContext user, Map<String, Object> args) {
        JsonNode company = findCompany(user, args);
        String status = company.path("status").asText("UNKNOWN");

        if ("SUSPENDED".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException("This company is already suspended.");
        }

        return "Are you sure you want to suspend "
                + company.path("companyName").asText("Unknown company")
                + " (Company ID: " + company.path("id").asText()
                + ")? Current status: " + status
                + ". Reason: " + args.get("reason") + ".";
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        try {
            JsonNode company = findCompany(user, args);
            long id = company.path("id").asLong();

            String reason = URLEncoder.encode(
                    args.get("reason").toString(),
                    StandardCharsets.UTF_8
            );

            JsonNode response = api.post(
                    Service.ADMIN,
                    "/api/admin/companies/" + id + "/suspend?reason=" + reason,
                    null,
                    user
            );

            String message = response.path("message").asText("Company suspended successfully.");

            return ToolResult.text(message);

        } catch (Exception e) {
            return ToolResult.text("Unable to suspend company: " + e.getMessage());
        }
    }

    private JsonNode findCompany(UserContext user, Map<String, Object> args) {
        JsonNode response = api.get(
                Service.ADMIN,
                "/api/admin/companies",
                user
        );

        JsonNode companies = response.isArray()
                ? response
                : response.path("data");

        if (args.get("companyId") != null) {
            long id = Long.parseLong(args.get("companyId").toString());

            for (JsonNode company : companies) {
                if (company.path("id").asLong() == id) {
                    return company;
                }
            }

            throw new IllegalArgumentException("Company ID " + id + " was not found.");
        }

        String name = args.get("companyName").toString().trim();
        JsonNode match = null;

        for (JsonNode company : companies) {
            if (company.path("companyName").asText()
                    .equalsIgnoreCase(name)) {
                if (match != null) {
                    throw new IllegalArgumentException(
                            "Multiple companies match that name. Please use a company ID."
                    );
                }
                match = company;
            }
        }

        if (match == null) {
            throw new IllegalArgumentException("Company '" + name + "' was not found.");
        }

        return match;
    }
}