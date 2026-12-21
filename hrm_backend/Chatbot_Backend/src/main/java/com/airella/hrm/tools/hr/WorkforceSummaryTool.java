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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Headcount of active employees per department. Read only. */
@Component
public class WorkforceSummaryTool implements HrmTool {

    private final HrmApiClient api;

    public WorkforceSummaryTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "workforce_summary";
    }

    @Override
public String description() {
    return "Gives the number of active employees in total and per department. "
            + "Use when an HR manager asks about headcount, team sizes or how many people work here. "
            + "Do not use it to list which departments exist; use list_departments for that.";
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
        JsonNode response = api.get(Service.EMPLOYEE, "/api/hr/employees", user);
        JsonNode data = response == null ? null : response.path("data");

        Map<String, Integer> perDepartment = new TreeMap<>();
        int total = 0;
        if (data != null && data.isArray()) {
            for (JsonNode employee : data) {
                if (!"ACTIVE".equalsIgnoreCase(employee.path("status").asText())) {
                    continue;
                }
                total++;
                JsonNode dept = employee.path("departmentName");
                String name = dept.isMissingNode() || dept.isNull() || dept.asText().isBlank()
                        ? "No department" : dept.asText();
                perDepartment.merge(name, 1, Integer::sum);
            }
        }

        if (total == 0) {
            return ToolResult.text("There are no active employees right now.");
        }

        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(perDepartment.entrySet());
        sorted.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()));

        List<List<String>> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : sorted) {
            rows.add(List.of(entry.getKey(), String.valueOf(entry.getValue())));
        }

        String summary = "There " + (total == 1 ? "is 1 active employee" : "are " + total + " active employees")
                + " across " + perDepartment.size()
                + (perDepartment.size() == 1 ? " department." : " departments.");

        return ToolResult.table(
                summary,
                new ToolResult.TableData(List.of("Department", "Active employees"), rows),
                null);
    }
}