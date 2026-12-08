package com.airella.hrm.tools.employee;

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

/**
 * Read-only Employee Assistant tool returning the logged-in employee's leave balances
 * from Employee Backend ({@code GET /api/employee/leave/balance}).
 */
@Component
public class GetLeaveBalanceTool implements HrmTool {

    private static final String LEAVE_BALANCE_PATH = "/api/employee/leave/balance";
    private static final String LEAVE_PAGE_PATH = "/employee/leave";

    private final HrmApiClient api;

    public GetLeaveBalanceTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "get_leave_balance";
    }

    @Override
    public String description() {
        return "Returns the logged-in employee's leave balances for each leave type for the current year, "
                + "including total, used (approved), and remaining days. Pending leave requests are not deducted.";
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
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        if (user == null || !user.hasRole("EMPLOYEE")) {
            throw new ToolDeniedException("Only employees can access employee leave balance.");
        }

        JsonNode response = api.get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, user);
        JsonNode data = response == null ? null : response.path("data");

        if (data == null || !data.isArray() || data.isEmpty()) {
            return ToolResult.text(
                    "You do not have any leave balances configured for the current year. "
                            + "Please check your Leave page or contact HR if leave entitlements are missing.");
        }

        List<List<String>> rows = new ArrayList<>(data.size());
        for (JsonNode balance : data) {
            rows.add(List.of(
                    text(balance, "leaveTypeName"),
                    text(balance, "year"),
                    text(balance, "totalDays"),
                    text(balance, "usedDays"),
                    text(balance, "remainingDays")));
        }

        String summary = rows.size() == 1
                ? "Here is your leave balance for 1 leave type based on approved leave usage (pending leave requests are not deducted)."
                : "Here are your leave balances for " + rows.size()
                        + " leave types based on approved leave usage (pending leave requests are not deducted).";

        return ToolResult.table(
                summary,
                new ToolResult.TableData(
                        List.of("Leave Type", "Year", "Total Days", "Used Days", "Remaining Days"),
                        rows),
                new ToolResult.Link("Open Leave Page", LEAVE_PAGE_PATH));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "-" : value.asText();
    }
}
