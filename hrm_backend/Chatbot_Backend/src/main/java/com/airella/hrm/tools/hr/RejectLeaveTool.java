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

/** Rejects one pending leave request with a reason. Changes data, so the user must confirm first. */
@Component
public class RejectLeaveTool implements HrmTool {

    private final HrmApiClient api;

    public RejectLeaveTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "reject_leave";
    }

    @Override
    public String description() {
        return "Rejects ONE pending leave request by its ID, with a reason. The user is asked to confirm first. "
                + "If the user did not give a reason, ask for it before calling this tool.";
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
                    },
                    "reason": {
                      "type": "string",
                      "description": "Why the request is rejected. Required."
                    }
                  },
                  "required": ["leaveId", "reason"]
                }
                """;
    }

    @Override
    public void validateArgs(Map<String, Object> args) {
        LeaveToolSupport.leaveId(args);
        LeaveToolSupport.reason(args);
    }

    @Override
    public String confirmationSummary(UserContext user, Map<String, Object> args) {
        long id = LeaveToolSupport.leaveId(args);
        String reason = LeaveToolSupport.reason(args);
        JsonNode leave = LeaveToolSupport.findPending(api, user, id);
        return "Reject " + LeaveToolSupport.describe(leave) + "? Reason: " + reason;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        long id = LeaveToolSupport.leaveId(args);
        String reason = LeaveToolSupport.reason(args);
        JsonNode response = api.post(
                Service.EMPLOYEE, "/api/hr/leave/" + id + "/reject?reason=" + reason, null, user);
        String who = response == null ? "" : response.path("data").path("employeeName").asText("");
        return ToolResult.text("Leave request #" + id
                + (who.isBlank() ? "" : " for " + who) + " has been rejected.");
    }
}