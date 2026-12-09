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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Summarises today's attendance for the company. Read only. */
@Component
public class TodaysAttendanceTool implements HrmTool {

    private static final int MAX_ROWS = 20;

    private final HrmApiClient api;

    public TodaysAttendanceTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "todays_attendance";
    }

    @Override
    public String description() {
        return "Summarises today's attendance: how many employees are present, late, on half day, "
                + "absent or have not clocked in yet, and lists the ones that need attention. "
                + "Use when an HR manager asks who is late, absent or missing today.";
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
        JsonNode employees = data(api.get(Service.EMPLOYEE, "/api/hr/employees", user));
        JsonNode attendance = data(api.get(Service.EMPLOYEE, "/api/hr/attendance/daily", user));

        List<JsonNode> active = new ArrayList<>();
        if (employees != null && employees.isArray()) {
            for (JsonNode employee : employees) {
                if ("ACTIVE".equalsIgnoreCase(employee.path("status").asText())) {
                    active.add(employee);
                }
            }
        }
        if (active.isEmpty()) {
            return ToolResult.text("There are no active employees to report attendance for.");
        }

        // First record per employee for today.
        Map<Long, JsonNode> recorded = new HashMap<>();
        if (attendance != null && attendance.isArray()) {
            for (JsonNode record : attendance) {
                recorded.putIfAbsent(record.path("employeeId").asLong(), record);
            }
        }

        int present = 0;
        int late = 0;
        int halfDay = 0;
        int absent = 0;
        int notClockedIn = 0;
        List<List<String>> rows = new ArrayList<>();

        // Employees with a record first (late, half day, absent), then those with no record.
        for (JsonNode employee : active) {
            JsonNode record = recorded.get(employee.path("id").asLong());
            if (record == null) {
                continue;
            }
            switch (record.path("status").asText("").toUpperCase()) {
                case "LATE" -> late++;
                case "HALF_DAY" -> halfDay++;
                case "ABSENT" -> absent++;
                default -> present++;
            }
            String status = record.path("status").asText("").toUpperCase();
            if (!status.equals("PRESENT") && rows.size() < MAX_ROWS) {
                rows.add(List.of(
                        text(employee, "fullName"),
                        text(employee, "departmentName"),
                        label(status),
                        text(record, "clockInTime")));
            }
        }
        for (JsonNode employee : active) {
            if (recorded.containsKey(employee.path("id").asLong())) {
                continue;
            }
            notClockedIn++;
            if (rows.size() < MAX_ROWS) {
                rows.add(List.of(
                        text(employee, "fullName"),
                        text(employee, "departmentName"),
                        "Not clocked in",
                        "-"));
            }
        }

        String summary = "Today: " + present + " present, " + late + " late, " + halfDay + " half day, "
                + absent + " absent, " + notClockedIn + " not clocked in yet ("
                + active.size() + " active employees).";

        if (rows.isEmpty()) {
            return ToolResult.text(summary);
        }
        return ToolResult.table(
                summary,
                new ToolResult.TableData(List.of("Employee", "Department", "Status", "Clock in"), rows),
                null);
    }

    private static String label(String status) {
        return switch (status) {
            case "LATE" -> "Late";
            case "HALF_DAY" -> "Half day";
            case "ABSENT" -> "Absent";
            default -> status;
        };
    }

    private static JsonNode data(JsonNode response) {
        return response == null ? null : response.path("data");
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "-" : value.asText();
    }
}