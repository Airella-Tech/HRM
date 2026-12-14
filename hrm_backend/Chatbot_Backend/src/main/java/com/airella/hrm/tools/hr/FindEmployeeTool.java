package com.airella.hrm.tools.hr;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Finds employees by name, employee ID, department or designation. Read only. */
@Component
public class FindEmployeeTool implements HrmTool {

    private static final int MAX_ROWS = 10;
    private static final int MAX_QUERY_LENGTH = 100;

    private final HrmApiClient api;

    public FindEmployeeTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "find_employee";
    }

    @Override
    public String description() {
        return "Finds employees in the user's company by name, employee ID (like EMP-0009), department "
                + "or designation. Use when an HR manager asks who someone is, or who works in a team.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.READ;
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("HR_MANAGER", "ADMIN");
    }

    @Override
    public String inputSchema() {
        return """
                {
                  "type": "object",
                  "properties": {
                    "query": {
                      "type": "string",
                      "description": "Part of a name, an employee ID, a department or a designation."
                    }
                  },
                  "required": ["query"]
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        Object raw = args == null ? null : args.get("query");
        String query = raw == null ? "" : raw.toString().trim();
        if (query.length() < 2) {
            return ToolResult.text("Please tell me a name, employee ID or department to search for.");
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            query = query.substring(0, MAX_QUERY_LENGTH);
        }
        String needle = query.toLowerCase(Locale.ROOT);

        JsonNode response = api.get(Service.EMPLOYEE, "/api/hr/employees", user);
        JsonNode data = response == null ? null : response.path("data");

        List<List<String>> rows = new ArrayList<>();
        int matches = 0;
        if (data != null && data.isArray()) {
            for (JsonNode employee : data) {
                if (!matches(employee, needle)) {
                    continue;
                }
                matches++;
                if (rows.size() < MAX_ROWS) {
                    rows.add(List.of(
                            text(employee, "employeeId"),
                            text(employee, "fullName"),
                            text(employee, "departmentName"),
                            text(employee, "designation"),
                            text(employee, "status")));
                }
            }
        }

        if (matches == 0) {
            return ToolResult.text("I couldn't find any employee matching \"" + query + "\".");
        }

        String summary = matches == 1
                ? "I found 1 employee matching \"" + query + "\"."
                : "I found " + matches + " employees matching \"" + query + "\""
                + (matches > MAX_ROWS ? " (showing the first " + MAX_ROWS + ")." : ".");

        return ToolResult.table(
                summary,
                new ToolResult.TableData(
                        List.of("Employee ID", "Name", "Department", "Designation", "Status"), rows),
                null);
    }

    private static boolean matches(JsonNode employee, String needle) {
        for (String field : List.of("fullName", "employeeId", "departmentName", "designation")) {
            JsonNode value = employee.path(field);
            if (!value.isMissingNode() && !value.isNull()
                    && value.asText().toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "-" : value.asText();
    }
}