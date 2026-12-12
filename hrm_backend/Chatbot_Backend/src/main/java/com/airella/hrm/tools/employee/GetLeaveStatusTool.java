package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Status of the logged-in employee's own leave requests. Read only. */
@Component
public class GetLeaveStatusTool implements HrmTool {

    private static final int MAX_ROWS = 10;

    private final HrmApiClient api;

    public GetLeaveStatusTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "get_leave_status";
    }

    @Override
    public String description() {
        return "Lists the logged-in employee's own leave requests (newest first) with their status "
                + "(pending, approved, rejected). Use when the user asks about the status of their leave requests. "
                + "Optionally filter by status.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.READ;
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("EMPLOYEE");
    }

    @Override
    public String inputSchema() {
        return """
                {
                  "type": "object",
                  "properties": {
                    "status": {
                      "type": "string",
                      "description": "Optional. Only show requests with this status: PENDING, APPROVED or REJECTED."
                    }
                  }
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        String wanted = args == null || args.get("status") == null
                ? "" : String.valueOf(args.get("status")).trim().toUpperCase(Locale.ROOT);

        JsonNode data = EmployeeToolSupport.data(
                EmployeeToolSupport.get(api, EmployeeApiPaths.MY_LEAVES, user));
        if (data == null || !data.isArray() || data.isEmpty()) {
            return ToolResult.text("You have not made any leave requests yet.");
        }

        List<JsonNode> leaves = new ArrayList<>();
        data.forEach(leaves::add);
        leaves.sort(Comparator.comparingLong((JsonNode n) -> n.path("id").asLong()).reversed());

        Map<String, Integer> counts = new LinkedHashMap<>();
        List<List<String>> rows = new ArrayList<>();
        int matching = 0;
        for (JsonNode leave : leaves) {
            String status = EmployeeToolSupport.text(leave, "status", "leaveStatus").toUpperCase(Locale.ROOT);
            if (!wanted.isEmpty() && !status.equals(wanted)) {
                continue;
            }
            matching++;
            counts.merge(status.toLowerCase(Locale.ROOT), 1, Integer::sum);
            if (rows.size() < MAX_ROWS) {
                rows.add(List.of(
                        EmployeeToolSupport.text(leave, "id"),
                        EmployeeToolSupport.text(leave, "leaveTypeName", "leaveType"),
                        EmployeeToolSupport.text(leave, "startDate"),
                        EmployeeToolSupport.text(leave, "endDate"),
                        EmployeeToolSupport.text(leave, "numberOfDays", "days"),
                        status));
            }
        }

        if (matching == 0) {
            return ToolResult.text("You have no " + wanted.toLowerCase(Locale.ROOT) + " leave requests.");
        }

        StringBuilder summary = new StringBuilder("You have ").append(matching)
                .append(matching == 1 ? " leave request" : " leave requests").append(" (");
        counts.forEach((status, n) -> summary.append(n).append(' ').append(status).append(", "));
        summary.setLength(summary.length() - 2);
        summary.append(')');
        if (matching > MAX_ROWS) {
            summary.append(". Showing the latest ").append(MAX_ROWS);
        }
        summary.append('.');

        return ToolResult.table(
                summary.toString(),
                new ToolResult.TableData(
                        List.of("ID", "Leave Type", "From", "To", "Days", "Status"), rows),
                new ToolResult.Link("Open Leave Page", EmployeeApiPaths.PAGE_LEAVE));
    }
}
