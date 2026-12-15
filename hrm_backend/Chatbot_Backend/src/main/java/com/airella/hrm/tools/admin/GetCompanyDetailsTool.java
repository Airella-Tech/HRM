
package com.airella.hrm.tools.admin;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolDeniedException;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class GetCompanyDetailsTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public GetCompanyDetailsTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "get_company_details";
    }

    @Override
    public String description() {
        return "Retrieve complete information about a registered company using "
                + "its company ID or company name. Use this when an administrator "
                + "asks for a company's registration, contact, status, or other details.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.READ;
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
                      "description": "The ID of the company, if known."
                    },
                    "companyName": {
                      "type": "string",
                      "description": "The exact or partial registered company name."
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
                long companyId = Long.parseLong(rawId.toString());

                if (companyId <= 0) {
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
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        try {
            long companyId;

            Object rawId = args.get("companyId");
            Object rawName = args.get("companyName");

            if (rawId != null && !rawId.toString().isBlank()) {
                companyId = Long.parseLong(rawId.toString());
            } else {
                String companyName = rawName.toString().trim();

                JsonNode response = hrmApiClient.get(
                        Service.ADMIN,
                        "/api/admin/companies",
                        user
                );

                JsonNode companies = response == null
                        ? null
                        : response.isArray() ? response : response.path("data");

                if (companies == null || !companies.isArray()) {
                    return ToolResult.text(
                            "I couldn't retrieve the registered companies."
                    );
                }

                List<JsonNode> matches = new ArrayList<>();

                for (JsonNode item : companies) {
                    String registeredName = item.path("companyName").asText("");

                    if (registeredName.equalsIgnoreCase(companyName)) {
                        matches.add(item);
                    }
                }

                if (matches.isEmpty()) {
                    return ToolResult.text(
                            "No company was found with the name '" + companyName + "'."
                    );
                }

                if (matches.size() > 1) {
                    return ToolResult.text(
                            "Multiple companies matched that name. Please provide "
                                    + "the company ID to identify the correct record."
                    );
                }

                companyId = matches.get(0).path("id").asLong();
            }

            JsonNode response = hrmApiClient.get(
                    Service.ADMIN,
                    "/api/admin/companies/" + companyId,
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Admin service returned an empty response."
                );
            }

            JsonNode company = response.path("data");

            if (company.isMissingNode() || company.isNull()) {
                if (response.has("companyName")) {
                    company = response;
                } else {
                    return ToolResult.text(
                            "I couldn't find company details for company ID "
                                    + companyId + "."
                    );
                }
            }

            List<String> columns = List.of("Field", "Value");
            List<List<String>> rows = new ArrayList<>();

            addRow(rows, "Company ID", company, "id");
            addRow(rows, "Company Name", company, "companyName");
            addRow(rows, "Registration Number", company, "registrationNumber");
            addRow(rows, "Email", company, "email");
            addRow(rows, "Phone", company, "phone");
            addRow(rows, "Address", company, "address");
            addRow(rows, "Website", company, "website");
            addRow(rows, "Industry", company, "industry");
            addRow(rows, "Contact Person", company, "contactPersonName");
            addRow(rows, "Contact Person Role", company, "contactPersonRole");
            addRow(rows, "Status", company, "status");
            addRow(rows, "Employee Count", company, "employeeCount");
            addRow(rows, "Rejection Reason", company, "rejectionReason");
            addRow(rows, "Notes", company, "notes");
            addRow(rows, "Created At", company, "createdAt");

            return ToolResult.table(
                    "Complete company details for "
                            + company.path("companyName").asText("company ID " + companyId)
                            + ":",
                    new ToolResult.TableData(columns, rows),
                    null
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view company details."
            );
        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve company details from the Admin service. "
                            + "Please check the company name or ID and try again."
            );
        }
    }

    private void addRow(
            List<List<String>> rows,
            String label,
            JsonNode company,
            String field
    ) {
        JsonNode value = company.path(field);

        String displayValue = value.isMissingNode() || value.isNull()
                ? "-"
                : value.asText("-");

        rows.add(List.of(label, displayValue));
    }
}
