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
public class ListCompaniesTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public ListCompaniesTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "list_companies";
    }

    @Override
    public String description() {
        return "Retrieve and display all registered companies in the HRM system. "
                + "Use this tool when an administrator wants to view or list companies. "
                + "Do not use it when the administrator asks for details about one specific company; "
                + "use get_company_details instead.";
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
                  "properties": {},
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        try {
            JsonNode response = hrmApiClient.get(
                    Service.ADMIN,
                    "/api/admin/companies",
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Admin service returned an empty response."
                );
            }

            JsonNode companies = response.isArray()
                    ? response
                    : response.path("data");

            if (!companies.isArray()) {
                return ToolResult.text(
                        "I couldn't read the company records returned by the Admin service."
                );
            }

            List<String> columns = List.of(
                    "ID",
                    "Company Name",
                    "Registration Number",
                    "Email",
                    "Phone",
                    "Industry",
                    "Status",
                    "Employees"
            );

            List<List<String>> rows = new ArrayList<>();

            for (JsonNode company : companies) {
                rows.add(List.of(
                        getValue(company, "id"),
                        getValue(company, "companyName"),
                        getValue(company, "registrationNumber"),
                        getValue(company, "email"),
                        getValue(company, "phone"),
                        getValue(company, "industry"),
                        getValue(company, "status"),
                        getValue(company, "employeeCount")
                ));
            }

            return ToolResult.table(
                    "I found " + rows.size() + " registered company record(s).",
                    new ToolResult.TableData(columns, rows),
                    null
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view company records."
            );
        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve company records from the Admin service. "
                            + "Please try again later."
            );
        }
    }

    private String getValue(JsonNode node, String field) {
        JsonNode value = node.path(field);

        if (value.isMissingNode() || value.isNull()) {
            return "-";
        }

        return value.asText("-");
    }
}
