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
import java.util.Map;
import java.util.Set;

/**
 * Guided attendance adjustment request (for example "I forgot to clock out yesterday").
 *
 * How the Employee Service works: POST /api/employee/attendance/adjustment-request takes an
 * existing attendance record id and a reason (query parameters) and flags that record for HR
 * review. It does not take times. So this tool
 *   1. finds the employee's OWN attendance record for the date (GET /attendance/history),
 *   2. puts the corrected times the user gave into the reason text, so HR can see them,
 *   3. submits the request after the user confirms (RiskLevel.ACTION).
 * The record id always comes from the Employee Service for the logged-in employee, never from the AI.
 */
@Component
public class RequestAttendanceAdjustmentTool implements HrmTool {

    private static final int MAX_USER_REASON = 120;
    /** attendance.adjustment_reason is a normal varchar(255) column. */
    private static final int MAX_STORED_REASON = 250;
    private static final int MAX_DAYS_BACK = 60;

    private final HrmApiClient api;

    public RequestAttendanceAdjustmentTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "request_attendance_adjustment";
    }

    @Override
    public String description() {
        return "Submits an attendance adjustment request to HR for one of the logged-in employee's own attendance "
                + "records, for example when they forgot to clock out. Needs the date, the correct clock-in and/or "
                + "clock-out time, and a reason. Ask the user for whatever is missing first. "
                + "The user must confirm before it is submitted.";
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
                    "date": {
                      "type": "string",
                      "description": "The day to correct, as YYYY-MM-DD. Must not be in the future."
                    },
                    "clockInTime": {
                      "type": "string",
                      "description": "Correct clock-in time as HH:mm (24-hour). Optional if only clock-out is wrong."
                    },
                    "clockOutTime": {
                      "type": "string",
                      "description": "Correct clock-out time as HH:mm (24-hour). Optional if only clock-in is wrong."
                    },
                    "reason": {
                      "type": "string",
                      "description": "Why the adjustment is needed, in the user's own words."
                    }
                  },
                  "required": ["date", "reason"]
                }
                """;
    }

    @Override
    public void validateArgs(Map<String, Object> args) {
        parse(args);
    }

    @Override
    public String confirmationSummary(UserContext user, Map<String, Object> args) {
        Request req = parse(args);
        JsonNode record = findRecord(user, req.date());

        String recordedIn = EmployeeToolSupport.shortTime(
                EmployeeToolSupport.text(record, "clockInTime", "checkInTime"));
        String recordedOut = EmployeeToolSupport.shortTime(
                EmployeeToolSupport.text(record, "clockOutTime", "checkOutTime"));
        String recorded = "clock-in " + (recordedIn.equals("-") ? "not recorded" : recordedIn)
                + ", clock-out " + (recordedOut.equals("-") ? "not recorded" : recordedOut);

        StringBuilder summary = new StringBuilder("Send an attendance adjustment request to HR for ")
                .append(req.date()).append(" (recorded: ").append(recorded)
                .append(")? You want: ");
        if (req.clockIn() != null) {
            summary.append("clock-in ").append(req.clockIn());
        }
        if (req.clockIn() != null && req.clockOut() != null) {
            summary.append(", ");
        }
        if (req.clockOut() != null) {
            summary.append("clock-out ").append(req.clockOut());
        }
        return summary.append(". Reason: ").append(req.reason()).toString();
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        Request req = parse(args);
        JsonNode record = findRecord(user, req.date());
        String attendanceId = EmployeeToolSupport.text(record, "id");

        String path = EmployeeApiPaths.ATTENDANCE_ADJUSTMENT
                + "?attendanceId=" + Long.parseLong(attendanceId)
                + "&reason=" + storedReason(req);
        try {
            EmployeeToolSupport.post(api, path, null, user);
            return new ToolResult(
                    "Your attendance adjustment request for " + req.date()
                            + " has been sent to HR for review. The times you gave are included in the request note.",
                    null,
                    new ToolResult.Link("Open Attendance Page", EmployeeApiPaths.PAGE_ATTENDANCE),
                    false);
        } catch (RestClientResponseException ex) {
            String reason = EmployeeToolSupport.clientErrorMessage(ex);
            if (reason != null) {
                return ToolResult.text("I couldn't submit the adjustment request: " + reason);
            }
            throw ex;
        }
    }

    // ------------------------------------------------------------------ helpers

    private record Request(LocalDate date, String clockIn, String clockOut, String reason) {
    }

    private Request parse(Map<String, Object> args) {
        LocalDate date = EmployeeToolSupport.date(args, "date", "date");
        String clockIn = EmployeeToolSupport.optionalTime(args, "clockInTime", "clock-in time");
        String clockOut = EmployeeToolSupport.optionalTime(args, "clockOutTime", "clock-out time");
        String reason = EmployeeToolSupport.queryText(
                EmployeeToolSupport.requiredText(args, "reason", "reason", MAX_USER_REASON), MAX_USER_REASON);
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("The reason is required. Ask the user for it.");
        }

        if (date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("The date cannot be in the future.");
        }
        if (date.isBefore(LocalDate.now().minusDays(MAX_DAYS_BACK))) {
            throw new IllegalArgumentException(
                    "Adjustments can only be requested for the last " + MAX_DAYS_BACK + " days.");
        }
        if (clockIn == null && clockOut == null) {
            throw new IllegalArgumentException(
                    "At least one of the correct clock-in or clock-out time is required. Ask the user for it.");
        }
        if (clockIn != null && clockOut != null && clockOut.compareTo(clockIn) <= 0) {
            throw new IllegalArgumentException("The clock-out time must be after the clock-in time.");
        }
        return new Request(date, clockIn, clockOut, reason);
    }

    /** The text HR will see: the corrected times plus the user's reason. Safe to put in a query string. */
    private static String storedReason(Request req) {
        StringBuilder text = new StringBuilder("Requested correction -");
        if (req.clockIn() != null) {
            text.append(" clock-in ").append(req.clockIn().replace(':', '.'));
        }
        if (req.clockOut() != null) {
            text.append(" clock-out ").append(req.clockOut().replace(':', '.'));
        }
        text.append(" - ").append(req.reason());
        return EmployeeToolSupport.queryText(text.toString(), MAX_STORED_REASON);
    }

    /**
     * The employee's own attendance record for the date that the request is about: the session with no
     * clock-out if there is one (the forgot-to-clock-out case), otherwise the latest session.
     */
    private JsonNode findRecord(UserContext user, LocalDate date) {
        String path = EmployeeApiPaths.ATTENDANCE_HISTORY + "?startDate=" + date + "&endDate=" + date;
        JsonNode data = EmployeeToolSupport.data(EmployeeToolSupport.get(api, path, user));
        if (data == null || !data.isArray() || data.isEmpty()) {
            throw new IllegalArgumentException("You have no attendance record on " + date
                    + ", so there is nothing to adjust. If you did not clock in at all that day, "
                    + "please speak to HR directly.");
        }

        JsonNode chosen = null;
        for (JsonNode record : data) {
            boolean open = record.path("clockOutTime").isMissingNode() || record.path("clockOutTime").isNull();
            if (open) {
                chosen = record;
                break;
            }
            if (chosen == null
                    || EmployeeToolSupport.text(record, "clockInTime")
                    .compareTo(EmployeeToolSupport.text(chosen, "clockInTime")) > 0) {
                chosen = record;
            }
        }

        if (chosen.path("isAdjustmentRequested").asBoolean(false)
                && "PENDING".equalsIgnoreCase(chosen.path("adjustmentStatus").asText(""))) {
            throw new IllegalArgumentException("An adjustment request for " + date
                    + " is already waiting for HR review.");
        }
        if (chosen.path("id").asLong(0) <= 0) {
            throw new IllegalArgumentException("I couldn't identify your attendance record for " + date + ".");
        }
        return chosen;
    }
}
