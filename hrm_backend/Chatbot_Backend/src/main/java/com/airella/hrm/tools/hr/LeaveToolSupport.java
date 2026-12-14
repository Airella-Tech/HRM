package com.airella.hrm.tools.hr;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.Service;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/** Argument validation and lookup shared by the leave action tools. */
final class LeaveToolSupport {

    private static final int MAX_REASON_LENGTH = 300;

    private LeaveToolSupport() {
    }

    static long leaveId(Map<String, Object> args) {
        Object raw = args == null ? null : args.get("leaveId");
        long id;
        if (raw instanceof Number n && n.doubleValue() == Math.floor(n.doubleValue())) {
            id = n.longValue();
        } else if (raw instanceof String s && s.trim().matches("\\d{1,12}")) {
            id = Long.parseLong(s.trim());
        } else {
            throw new IllegalArgumentException("A valid leave request ID is required.");
        }
        if (id <= 0) {
            throw new IllegalArgumentException("A valid leave request ID is required.");
        }
        return id;
    }

    /**
     * Rejection reason. Special characters are removed because the reason is sent in the
     * URL query string; this also blocks attempts to smuggle extra parameters.
     */
    static String reason(Map<String, Object> args) {
        Object raw = args == null ? null : args.get("reason");
        String text = raw == null ? "" : String.valueOf(raw);
        String clean = text.replaceAll("[^\\p{L}\\p{N} .,'()\\-:;!]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException(
                    "A reason is required to reject a leave request. Ask the user for the reason.");
        }
        if (clean.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException(
                    "The reason is too long (maximum " + MAX_REASON_LENGTH + " characters).");
        }
        return clean;
    }

    /** The pending request with this id in the user's company, or an IllegalArgumentException. */
    static JsonNode findPending(HrmApiClient api, UserContext user, long id) {
        JsonNode response = api.get(Service.EMPLOYEE, "/api/hr/leave/pending", user);
        JsonNode data = response == null ? null : response.path("data");
        if (data != null && data.isArray()) {
            for (JsonNode leave : data) {
                if (leave.path("id").asLong() == id) {
                    return leave;
                }
            }
        }
        throw new IllegalArgumentException("No pending leave request with ID " + id + " was found.");
    }

    static String describe(JsonNode leave) {
        return leave.path("numberOfDays").asText("?") + " day(s) of "
                + leave.path("leaveTypeName").asText("leave") + " for "
                + leave.path("employeeName").asText("the employee") + " ("
                + leave.path("startDate").asText("?") + " to "
                + leave.path("endDate").asText("?") + ")";
    }
}