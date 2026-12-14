package com.airella.hrm.tools.hr;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/** Approves one pending leave request. Changes data, so the user must confirm first. */
@Component
public class ApproveLeaveTool implements HrmTool {

    private final HrmApiClient api;

    public ApproveLeaveTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "approve_leave";
    }

    @Override
    public String description() {
        return "Approves ONE pending leave request by its ID. The user is asked to confirm before anything changes. "
                + "Use list_pending_leaves first if you do not know the ID.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.ACTION;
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
                    "leaveId": {
                      "type": "integer",
                      "description": "The ID of the pending leave request, as shown by list_pending_leaves."
                    }
                  },
                  "required": ["leaveId"]
                }
                """;
    }

    @Override
    public void validateArgs(Map<String, Object> args) {
        LeaveToolSupport.leaveId(args);
    }

    @Override
    public String confirmationSummary(UserContext user, Map<String, Object> args) {
        long id = LeaveToolSupport.leaveId(args);
        JsonNode leave = LeaveToolSupport.findPending(api, user, id);
        return "Approve " + LeaveToolSupport.describe(leave) + "?";
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        long id = LeaveToolSupport.leaveId(args);
        JsonNode response = api.post(Service.EMPLOYEE, "/api/hr/leave/" + id + "/approve", null, user);
        String who = response == null ? "" : response.path("data").path("employeeName").asText("");
        return ToolResult.text("Leave request #" + id
                + (who.isBlank() ? "" : " for " + who) + " has been approved.");
    }
}