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
import java.util.Map;
import java.util.Set;

/** Lists the departments that exist in the user's company. Read only. */
@Component
public class ListDepartmentsTool implements HrmTool {

    private static final int MAX_ROWS = 30;

    private final HrmApiClient api;

    public ListDepartmentsTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "list_departments";
    }

    @Override
    public String description() {
        return "Lists the departments that exist in the company, with their code, manager and "
                + "number of employees. Use when an HR manager asks what departments the company has. "
                + "For headcount per department use workforce_summary instead.";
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
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        JsonNode response = api.get(Service.HR, "/api/hr/departments", user);
        JsonNode data = response == null ? null : response.path("data");

        if (data == null || !data.isArray() || data.isEmpty()) {
            return ToolResult.text("There are no departments set up yet.");
        }

        List<List<String>> rows = new ArrayList<>();
        int shown = 0;
        for (JsonNode dept : data) {
            if (shown >= MAX_ROWS) {
                break;
            }
            String manager = dept.path("managerName").asText("");
            rows.add(List.of(
                    dept.path("name").asText("-"),
                    dept.path("shortCode").asText("-"),
                    manager.isBlank() ? "-" : manager,
                    String.valueOf(dept.path("employeeCount").asInt(0))));
            shown++;
        }

        int total = data.size();
        String summary = "The company has " + total + (total == 1 ? " department." : " departments.");
        return ToolResult.table(
                summary,
                new ToolResult.TableData(List.of("Department", "Code", "Manager", "Employees"), rows),
                null);
    }
}