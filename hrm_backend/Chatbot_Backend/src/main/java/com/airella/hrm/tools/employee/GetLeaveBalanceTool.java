
package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolDeniedException;
import com.airella.hrm.tools.ToolResult;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Temporary fake read-only Employee tool returning clearly labelled mock leave
 * balances.
 * Will be connected through Member 2's tool registry and later backed by
 * Employee_Backend.
 */
@Component
public class GetLeaveBalanceTool implements HrmTool {

    @Override
    public String name() {
        return "get_leave_balance";
    }

    @Override
    public String description() {
        return "Returns sample (mock) remaining leave balances by leave type for the logged-in employee. "
                + "Does not connect to live Employee Service data yet.";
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

        ToolResult.TableData mockTable = new ToolResult.TableData(
                List.of("Leave Type", "Total Days", "Used Days", "Remaining (Mock)"),
                List.of(
                        List.of("Annual Leave", "14", "6", "8"),
                        List.of("Sick Leave", "7", "2", "5"),
                        List.of("Casual Leave", "5", "2", "3")));
        ToolResult.Link leaveLink = new ToolResult.Link("Open Leave Page", "/employee/leave");

        return ToolResult.table(
                "Mock leave balance data (not live HR records): Annual leave: 8 days remaining; Sick leave: 5 days remaining; Casual leave: 3 days remaining.",
                mockTable,
                leaveLink);
    }
}
