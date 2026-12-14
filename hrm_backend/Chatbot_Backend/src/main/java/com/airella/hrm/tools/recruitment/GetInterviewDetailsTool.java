
package com.airella.hrm.tools.recruitment;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class GetInterviewDetailsTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public GetInterviewDetailsTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "get_interview_details";
    }

    @Override
    public String description() {
        return "Retrieve existing interview information from the Recruitment service. "
                + "Use applicationId when the user asks for interview history, "
                + "all interviews, interview rounds, statuses, or template version IDs "
                + "for an application. This returns all interviews belonging to that application. "
                + "Use interviewId only when the user asks for the details of one specific interview. "
                + "Do not use list_applications to retrieve interview history. "
                + "This tool is read-only and never schedules or modifies interviews.";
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
                    "applicationId": {
                      "type": "integer",
                      "description": "Application ID. Use this to retrieve all existing interviews for an application."
                    },
                    "interviewId": {
                      "type": "integer",
                      "description": "Specific interview ID. Use this only to retrieve one interview's full details."
                    }
                  }
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        try {
            Long applicationId = getId(args, "applicationId");
            Long interviewId = getId(args, "interviewId");

            if (applicationId != null && interviewId != null) {
                return ToolResult.text(
                        "Please provide either an application ID or an interview ID, not both."
                );
            }

            if (applicationId != null) {
                return getApplicationInterviewHistory(user, applicationId);
            }

            if (interviewId != null) {
                return getSingleInterview(user, interviewId);
            }

            return ToolResult.text(
                    "Please provide an application ID to retrieve interview history "
                            + "or an interview ID to retrieve one interview."
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view interview information."
            );

        } catch (IllegalArgumentException exception) {
            return ToolResult.text(exception.getMessage());

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve interview information from the Recruitment service. "
                            + "Please try again later."
            );
        }
    }

    private ToolResult getApplicationInterviewHistory(
            UserContext user,
            Long applicationId) {

        JsonNode response = hrmApiClient.get(
                Service.RECRUITMENT,
                "/api/recruitment/interviews",
                user
        );

        JsonNode interviews = response != null && response.has("data")
                ? response.path("data")
                : response;

        if (interviews == null || !interviews.isArray()) {
            return ToolResult.text(
                    "The Recruitment service returned an invalid interview list."
            );
        }

        List<JsonNode> matchingInterviews = new ArrayList<>();

        for (JsonNode interview : interviews) {
            if (interview.path("applicationId").asLong(-1) == applicationId) {
                matchingInterviews.add(interview);
            }
        }

        if (matchingInterviews.isEmpty()) {
            return ToolResult.text(
                    "No existing interviews were found for Application ID "
                            + applicationId + "."
            );
        }

        matchingInterviews.sort((first, second) ->
                Long.compare(
                        first.path("id").asLong(),
                        second.path("id").asLong()
                )
        );

        StringBuilder result = new StringBuilder();
        result.append("Interview history for Application ID ")
                .append(applicationId)
                .append(":\n\n");

        result.append("| Interview ID | Interview Round | Status | Template Version ID |\n");
        result.append("|---|---|---|---|\n");

        for (JsonNode interview : matchingInterviews) {
            result.append("| ")
                    .append(getValue(interview, "id"))
                    .append(" | ")
                    .append(getValue(interview, "interviewRound"))
                    .append(" | ")
                    .append(getValue(interview, "status"))
                    .append(" | ")
                    .append(getValue(interview, "templateVersionId"))
                    .append(" |\n");
        }

        result.append("\nTotal interviews found: ")
                .append(matchingInterviews.size());

        return ToolResult.text(result.toString());
    }

    private ToolResult getSingleInterview(
            UserContext user,
            Long interviewId) {

        JsonNode response = hrmApiClient.get(
                Service.RECRUITMENT,
                "/api/recruitment/interviews/" + interviewId,
                user
        );

        JsonNode interview = response != null && response.has("data")
                ? response.path("data")
                : response;

        if (interview == null || !interview.isObject() || interview.isEmpty()) {
            return ToolResult.text(
                    "I couldn't find interview details for interview ID "
                            + interviewId + "."
            );
        }

        Map<String, String> details = new LinkedHashMap<>();

        details.put("Interview ID", getValue(interview, "id"));
        details.put("Application ID", getValue(interview, "applicationId"));
        details.put("Candidate Name", getValue(interview, "candidateName"));
        details.put("Candidate Email", getValue(interview, "candidateEmail"));
        details.put("Vacancy ID", getValue(interview, "vacancyId"));
        details.put("Vacancy", getValue(interview, "vacancyTitle"));
        details.put("Interview Round", getValue(interview, "interviewRound"));
        details.put("Interview Date", getValue(interview, "interviewDate"));
        details.put("Interview Time", getValue(interview, "interviewTime"));
        details.put("Duration (minutes)", getValue(interview, "durationMinutes"));
        details.put("Interviewer", getValue(interview, "interviewerName"));
        details.put("Interview Type", getValue(interview, "interviewType"));
        details.put("Meeting Link", getValue(interview, "meetingLink"));
        details.put("Location", getValue(interview, "location"));
        details.put("Status", getValue(interview, "status"));
        details.put("Invitation Status", getValue(interview, "invitationStatus"));
        details.put("Template Version ID", getValue(interview, "templateVersionId"));
        details.put("Notes", getValue(interview, "notes"));

        StringBuilder result = new StringBuilder(
                "Here are the interview details:\n\n"
        );

        details.forEach((label, value) ->
                result.append("**")
                        .append(label)
                        .append(":** ")
                        .append(value)
                        .append("\n")
        );

        return ToolResult.text(result.toString());
    }

    private Long getId(Map<String, Object> args, String field) {

        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        try {
            Long id = Long.valueOf(value.toString());

            if (id <= 0) {
                throw new IllegalArgumentException(
                        field + " must be a positive number."
                );
            }

            return id;

        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    field + " must be a valid number."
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
