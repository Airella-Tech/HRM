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

/** Lists leave requests waiting for approval. Read only. */
@Component
public class ListPendingLeavesTool implements HrmTool {

    private static final int MAX_ROWS = 20;

    private final HrmApiClient api;

    public ListPendingLeavesTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "list_pending_leaves";
    }

    @Override
    public String description() {
        return "Lists leave requests that are waiting for approval in the user's company. "
                + "Use when an HR manager asks who has pending leave, or what needs approving.";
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
                JsonNode response = api.get(Service.EMPLOYEE, "/api/hr/leave/pending", user);
        JsonNode data = response == null ? null : response.path("data");

        if (data == null || !data.isArray() || data.isEmpty()) {
            return ToolResult.text("There are no pending leave requests right now.");
        }

        List<List<String>> rows = new ArrayList<>();
        int shown = 0;
        for (JsonNode leave : data) {
            if (shown++ >= MAX_ROWS) {
                break;
            }
            rows.add(List.of(
                    text(leave, "id"),
                    text(leave, "employeeName"),
                    text(leave, "leaveTypeName"),
                    text(leave, "startDate"),
                    text(leave, "endDate"),
                    text(leave, "numberOfDays")
            ));
        }

        int total = data.size();
        String summary = total == 1
                ? "There is 1 pending leave request."
                : "There are " + total + " pending leave requests"
                + (total > MAX_ROWS ? " (showing the first " + MAX_ROWS + ")." : ".");

        return ToolResult.table(
                summary,
                new ToolResult.TableData(
                        List.of("ID", "Employee", "Leave type", "From", "To", "Days"), rows),
                null);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "-" : value.asText();
    }
}