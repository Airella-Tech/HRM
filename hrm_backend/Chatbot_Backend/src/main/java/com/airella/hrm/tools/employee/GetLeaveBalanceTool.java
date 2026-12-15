package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component; //test

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only Employee Assistant tool returning the logged-in employee's leave balances
 * from Employee Backend ({@code GET /api/employee/leave/balance}).
 *
 * The role check is done once, centrally, by ToolRegistry / ToolPermissionService, so this
 * class no longer repeats it (that made the tool fail for HR users working in the Employee area).
 */
@Component
public class GetLeaveBalanceTool implements HrmTool {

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
        return "Returns the logged-in employee's own leave balances for each leave type for the current year "
                + "(total, used and remaining days). Use when the user asks how many leave days they have left.";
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
        JsonNode data = EmployeeToolSupport.data(
                EmployeeToolSupport.get(api, EmployeeApiPaths.LEAVE_BALANCE, user));

        if (data == null || !data.isArray() || data.isEmpty()) {
            return ToolResult.text(
                    "You do not have any leave balances configured for the current year. "
                            + "Please check your Leave page or contact HR if leave entitlements are missing.");
        }

        List<List<String>> rows = new ArrayList<>(data.size());
        for (JsonNode balance : data) {
            rows.add(List.of(
                    EmployeeToolSupport.text(balance, "leaveTypeName"),
                    EmployeeToolSupport.text(balance, "year"),
                    EmployeeToolSupport.text(balance, "totalDays"),
                    EmployeeToolSupport.text(balance, "usedDays"),
                    EmployeeToolSupport.text(balance, "remainingDays")));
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
                new ToolResult.Link("Open Leave Page", EmployeeApiPaths.PAGE_LEAVE));
    }
}
