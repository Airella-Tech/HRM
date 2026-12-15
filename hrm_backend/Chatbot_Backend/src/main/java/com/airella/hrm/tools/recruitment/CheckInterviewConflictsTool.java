
package com.airella.hrm.tools.recruitment;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolDeniedException;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class CheckInterviewConflictsTool implements HrmTool {

    private final HrmApiClient hrmApiClient;
    private final ObjectMapper objectMapper;

    public CheckInterviewConflictsTool(
            HrmApiClient hrmApiClient,
            ObjectMapper objectMapper) {
        this.hrmApiClient = hrmApiClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "check_interview_conflicts";
    }

    @Override
    public String description() {
        return "Check whether a specific employee is available to conduct an interview. "
                + "Use this tool when the user provides an interviewer or employee name "
                + "and asks to check availability for a date and time. "
                + "Required inputs are interviewDate and interviewTime. "
                + "Provide interviewerName when the user gives an employee name. "
                + "The backend resolves the employee within the current company. "
                + "Alternatively, interviewerIds can be provided when internal IDs are available. "
                + "Provide either interviewerName or interviewerIds, not both. "
                + "The tool checks existing interview bookings and approved leave. "
                + "Do not ask the user for internal IDs when they have provided an employee name. "
                + "Do not use list_applications or get_interview_details for employee lookup. "
                + "This tool is strictly read-only. It never creates, schedules, or modifies interviews.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.READ;
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("RECRUITER");
    }

    @Override
    public String inputSchema() {
        return """
                {
                  "type": "object",
                  "properties": {
                    "interviewDate": {
                      "type": "string",
                      "description": "Proposed interview date in YYYY-MM-DD format."
                    },
                    "interviewTime": {
                      "type": "string",
                      "description": "Proposed interview time in HH:mm 24-hour format."
                    },
                    "durationMinutes": {
                      "type": "integer",
                      "description": "Proposed interview duration in minutes. Optional; defaults to 60."
                    },
                    "interviewerName": {
                      "type": "string",
                      "description": "Full name of the employee whose interviewer availability must be checked. Use this when the user provides a name."
                    },
                    "interviewerIds": {
                      "type": "array",
                      "items": {
                        "type": "integer"
                      },
                      "description": "Internal user IDs of interviewers. Use only when IDs are available instead of a name."
                    }
                  },
                  "required": [
                    "interviewDate",
                    "interviewTime"
                  ]
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        String interviewDate = null;
        String interviewTime = null;

        try {
            interviewDate = getRequiredString(args, "interviewDate");
            interviewTime = getRequiredString(args, "interviewTime");

            String interviewerName = getOptionalString(
                    args,
                    "interviewerName"
            );

            List<Long> interviewerIds = null;

            boolean hasName =
                    interviewerName != null && !interviewerName.isBlank();

            boolean hasIds =
                    args.get("interviewerIds") != null;

            if (!hasName && !hasIds) {
                throw new IllegalArgumentException(
                        "Please provide the interviewer's full name to check availability."
                );
            }

            if (hasName && hasIds) {
                throw new IllegalArgumentException(
                        "Provide either an interviewer name or interviewer IDs, not both."
                );
            }

            if (hasIds) {
                interviewerIds = getInterviewerIds(args);
            }

            Integer durationMinutes = getDuration(args);

            Map<String, Object> request = new LinkedHashMap<>();
            request.put("interviewDate", interviewDate);
            request.put("interviewTime", interviewTime);
            request.put("durationMinutes", durationMinutes);

            if (hasName) {
                request.put("interviewerName", interviewerName);
            } else {
                request.put("interviewerIds", interviewerIds);
            }

            JsonNode response = hrmApiClient.post(
                    Service.RECRUITMENT,
                    "/api/recruitment/interviews/check-conflicts",
                    request,
                    user
            );

            JsonNode result = response != null && response.has("data")
                    ? response.path("data")
                    : response;

            if (result == null || !result.isObject() || result.isEmpty()) {
                return ToolResult.text(
                        "The Recruitment service returned an invalid conflict-check response."
                );
            }

            return formatResult(result, interviewDate, interviewTime);

        } catch (ToolDeniedException exception) {

            return ToolResult.text(
                    "You don't have permission to check interview scheduling conflicts."
            );

        } catch (IllegalArgumentException exception) {

            return ToolResult.text(exception.getMessage());

        } catch (RestClientResponseException exception) {

            int status = exception.getStatusCode().value();

            if (status == 400 || status == 409) {

                String errorMessage = extractErrorMessage(
                        exception.getResponseBodyAsString()
                );

                return formatConflictResult(
                        errorMessage,
                        interviewDate,
                        interviewTime
                );
            }

            return ToolResult.text(
                    "I couldn't check interviewer availability. "
                            + "Please try again later."
            );

        } catch (Exception exception) {

            return ToolResult.text(
                    "I couldn't check interviewer availability. "
                            + "Please try again later."
            );
        }
    }

    private ToolResult formatResult(
            JsonNode result,
            String interviewDate,
            String interviewTime) {

        StringBuilder message = new StringBuilder();

        message.append("Interview scheduling conflict check\n\n");
        message.append("**Date:** ").append(interviewDate).append("\n");
        message.append("**Time:** ").append(interviewTime).append("\n");
        message.append("**Duration:** ")
                .append(getValue(result, "durationMinutes"))
                .append(" minutes\n");

        JsonNode available = result.path("available");

        if (available.isBoolean()) {
            message.append("**Availability:** ")
                    .append(available.asBoolean()
                            ? "Available"
                            : "Conflicts found")
                    .append("\n");
        }

        JsonNode interviewerNames = result.path("interviewerNames");

        if (interviewerNames.isArray() && !interviewerNames.isEmpty()) {
            message.append("\n**Interviewers:**\n");

            for (JsonNode name : interviewerNames) {
                message.append("- ")
                        .append(name.asText())
                        .append("\n");
            }
        }

        String explanation = getValue(result, "message");

        if (!"-".equals(explanation)) {
            message.append("\n").append(explanation);
        }

        message.append("\n\nNo interview has been scheduled.");

        return ToolResult.text(message.toString());
    }

    private ToolResult formatConflictResult(
            String errorMessage,
            String interviewDate,
            String interviewTime) {

        StringBuilder message = new StringBuilder();

        message.append("**Availability: Not Available**\n\n");

        if (interviewDate != null) {
            message.append("**Date:** ")
                    .append(interviewDate)
                    .append("\n");
        }

        if (interviewTime != null) {
            message.append("**Time:** ")
                    .append(interviewTime)
                    .append("\n\n");
        }

        message.append(errorMessage);

        message.append("\n\nPlease select another time or interviewer.");

        message.append("\n\nNo interview has been scheduled.");

        return ToolResult.text(message.toString());
    }

    private String extractErrorMessage(String responseBody) {

        if (responseBody == null || responseBody.isBlank()) {
            return "A scheduling conflict or validation error was detected.";
        }

        try {
            JsonNode errorResponse = objectMapper.readTree(responseBody);

            JsonNode message = errorResponse.path("message");

            if (!message.isMissingNode()
                    && !message.isNull()
                    && !message.asText().isBlank()) {
                return message.asText();
            }

            JsonNode error = errorResponse.path("error");

            if (!error.isMissingNode()
                    && !error.isNull()
                    && !error.asText().isBlank()) {
                return error.asText();
            }

        } catch (Exception ignored) {
            // Do not expose an unstructured HTTP response body.
        }

        return "A scheduling conflict or validation error was detected.";
    }

    private String getRequiredString(
            Map<String, Object> args,
            String field) {

        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException(
                    "Please provide " + field
                            + " to check interview availability."
            );
        }

        return value.toString().trim();
    }

    private String getOptionalString(
            Map<String, Object> args,
            String field) {

        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        return value.toString().trim();
    }

    private List<Long> getInterviewerIds(Map<String, Object> args) {

        Object value = args.get("interviewerIds");

        if (!(value instanceof List<?> values) || values.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please provide at least one interviewer ID to check availability."
            );
        }

        try {
            List<Long> ids = values.stream()
                    .map(item -> Long.valueOf(item.toString()))
                    .toList();

            if (ids.stream().anyMatch(id -> id <= 0)) {
                throw new IllegalArgumentException(
                        "Interviewer IDs must be positive numbers."
                );
            }

            return ids;

        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Interviewer IDs must contain valid numbers."
            );
        }
    }

    private Integer getDuration(Map<String, Object> args) {

        Object value = args.get("durationMinutes");

        if (value == null) {
            return 60;
        }

        try {
            int duration = Integer.parseInt(value.toString());

            if (duration < 1 || duration > 480) {
                throw new IllegalArgumentException(
                        "Interview duration must be between 1 and 480 minutes."
                );
            }

            return duration;

        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Interview duration must be a valid number."
            );
        }
    }

    private String getValue(JsonNode node, String field) {

        JsonNode value = node.path(field);

        if (value.isMissingNode() || value.isNull()
                || value.asText().isBlank()) {
            return "-";
        }

        return value.asText("-");
    }
}
