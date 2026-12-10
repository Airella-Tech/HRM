package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Guided leave application (the main demo).
 *
 * The AI collects leave type, start date, end date and reason in conversation and calls this
 * tool only when it has all four. The tool is RiskLevel.ACTION, so the existing confirmation
 * pipeline (ToolExecutor.prepareAction -> /api/chat/confirm) shows a Yes/No card and runs
 * execute() only after the user presses Yes.
 *
 * NOTE: it is ACTION (not GUIDED) on purpose. HrmToolCallback only routes ACTION tools through
 * the confirmation flow; a GUIDED tool would be executed immediately.
 */
@Component
public class ApplyLeaveTool implements HrmTool {

    private static final int MAX_REASON_LENGTH = 300;
    private static final int MAX_SPAN_DAYS = 60;

    private final HrmApiClient api;

    public ApplyLeaveTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "apply_leave";
    }

    @Override
    public String description() {
        return "Submits a leave request for the logged-in employee. Call it ONLY when you know all four values: "
                + "leave type, start date, end date and reason. Ask the user for whatever is missing first. "
                + "The user is shown a summary and must confirm before anything is submitted.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.ACTION;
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
                    "leaveType": {
                      "type": "string",
                      "description": "Name of the leave type, for example Annual, Sick or Casual."
                    },
                    "startDate": {
                      "type": "string",
                      "description": "First day of leave, as YYYY-MM-DD."
                    },
                    "endDate": {
                      "type": "string",
                      "description": "Last day of leave, as YYYY-MM-DD. Same as startDate for a single day."
                    },
                    "reason": {
                      "type": "string",
                      "description": "Short reason for the leave, in the user's own words."
                    }
                  },
                  "required": ["leaveType", "startDate", "endDate", "reason"]
                }
                """;
    }

    // ------------------------------------------------------------------ validation + summary

    @Override
    public void validateArgs(Map<String, Object> args) {
        parse(args);
    }

    @Override
    public String confirmationSummary(UserContext user, Map<String, Object> args) {
        Request req = parse(args);
        JsonNode balance = findBalance(user, req.leaveType());

        String typeName = EmployeeToolSupport.text(balance, "leaveTypeName");
        double remaining = balance.path("remainingDays").asDouble(Double.NaN);
        long days = EmployeeToolSupport.weekdays(req.start(), req.end());

        if (days == 0) {
            throw new IllegalArgumentException(
                    "The selected dates fall on a weekend, so no working days would be requested.");
        }
        if (!Double.isNaN(remaining) && days > remaining) {
            throw new IllegalArgumentException("You only have " + trim(remaining) + " day(s) of "
                    + typeName + " left, but these dates need about " + days + " working day(s).");
        }

        return "Apply for " + typeName + " from " + req.start() + " to " + req.end()
                + " (about " + days + " working day(s))? Reason: " + req.reason();
    }

    // ------------------------------------------------------------------ execution (only after Yes)

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        Request req = parse(args);
        JsonNode balance = findBalance(user, req.leaveType());

        Map<String, Object> body = new LinkedHashMap<>();
        JsonNode typeId = balance.path("leaveTypeId");
        if (!typeId.isMissingNode() && !typeId.isNull()) {
            body.put("leaveTypeId", typeId.asLong());
        }
        body.put("startDate", req.start().toString());
        body.put("endDate", req.end().toString());
        body.put("reason", req.reason());

        try {
            JsonNode response = EmployeeToolSupport.post(api, EmployeeApiPaths.APPLY_LEAVE, body, user);
            JsonNode created = EmployeeToolSupport.data(response);
            String id = created == null ? "-" : EmployeeToolSupport.text(created, "id");
            return new ToolResult(
                    "Your " + EmployeeToolSupport.text(balance, "leaveTypeName") + " request from "
                            + req.start() + " to " + req.end() + " has been submitted"
                            + (id.equals("-") ? "" : " (request #" + id + ")")
                            + " and is waiting for approval.",
                    null,
                    new ToolResult.Link("Open Leave Page", EmployeeApiPaths.PAGE_LEAVE),
                    false);
        } catch (RestClientResponseException ex) {
            String reason = EmployeeToolSupport.clientErrorMessage(ex);
            if (reason != null) {
                return ToolResult.text("I couldn't submit the leave request: " + reason);
            }
            throw ex; // 5xx: ToolExecutor logs it and gives the generic friendly message
        }
    }

    // ------------------------------------------------------------------ helpers

    private record Request(String leaveType, LocalDate start, LocalDate end, String reason) {
    }

    private Request parse(Map<String, Object> args) {
        String leaveType = EmployeeToolSupport.requiredText(args, "leaveType", "leave type", 60);
        LocalDate start = EmployeeToolSupport.date(args, "startDate", "start date");
        LocalDate end = EmployeeToolSupport.date(args, "endDate", "end date");
        String reason = EmployeeToolSupport.requiredText(args, "reason", "reason", MAX_REASON_LENGTH);

        if (end.isBefore(start)) {
            throw new IllegalArgumentException("The end date cannot be before the start date.");
        }
        if (start.plusDays(MAX_SPAN_DAYS).isBefore(end)) {
            throw new IllegalArgumentException("A single request can cover at most " + MAX_SPAN_DAYS + " days.");
        }
        return new Request(leaveType, start, end, reason);
    }

    /** The employee's balance row for the requested leave type (also proves the type exists for them). */
    private JsonNode findBalance(UserContext user, String requested) {
        JsonNode data = EmployeeToolSupport.data(
                EmployeeToolSupport.get(api, EmployeeApiPaths.LEAVE_BALANCE, user));
        if (data == null || !data.isArray() || data.isEmpty()) {
            throw new IllegalArgumentException(
                    "You have no leave types configured, so a leave request cannot be made. Please contact HR.");
        }

        String want = requested.trim().toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>();
        List<JsonNode> partial = new ArrayList<>();
        for (JsonNode balance : data) {
            String name = EmployeeToolSupport.text(balance, "leaveTypeName");
            String lower = name.toLowerCase(Locale.ROOT);
            names.add(name);
            if (lower.equals(want)) {
                return balance;
            }
            if (lower.contains(want) || want.contains(lower)) {
                partial.add(balance);
            }
        }
        if (partial.size() == 1) {
            return partial.get(0);
        }
        if (partial.size() > 1) {
            throw new IllegalArgumentException(
                    "'" + requested + "' matches more than one leave type. Which one do you mean: "
                            + String.join(", ", names) + "?");
        }
        throw new IllegalArgumentException("I couldn't find a leave type called '" + requested
                + "'. Your leave types are: " + String.join(", ", names) + ".");
    }

    private static String trim(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
