
package com.airella.hrm.tools.recruitment;

import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.PendingActionService;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolDeniedException;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ScheduleInterviewTool implements HrmTool {

    private final PendingActionService pendingActionService;
    private final HrmApiClient hrmApiClient;

    public ScheduleInterviewTool(
            PendingActionService pendingActionService,
            HrmApiClient hrmApiClient
    ) {
        this.pendingActionService = pendingActionService;
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "schedule_interview";
    }

    @Override
    public String description() {
        return """
                Prepare an interview for scheduling.

                Use this tool when a recruiter wants to schedule an interview.
                Collect the required details:
                applicationId, candidateName, candidateEmail, vacancyId,
                vacancyTitle, interviewRound, interviewDate, interviewTime,
                interviewType.

                Optional details:
                durationMinutes, interviewerName, interviewerIds, meetingLink,
                physicalLocationId and notes.

                For Physical interviews, physicalLocationId is required.
                For Online interviews, meetingLink is optional.
                Dates must use yyyy-MM-dd and times must use HH:mm.

                Do not invent IDs. Ask the user for missing information.
                This tool validates the proposed schedule with the Recruitment
                service before creating a pending confirmation.

                If validation fails, do not create a pending action.
                If validation succeeds, show the complete details and request
                explicit recruiter confirmation.

                This tool DOES NOT schedule the interview immediately.
                The interview is created only after the recruiter confirms.
                """;
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.GUIDED;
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
                      "minimum": 1
                    },
                    "candidateName": {
                      "type": "string"
                    },
                    "candidateEmail": {
                      "type": "string"
                    },
                    "vacancyId": {
                      "type": "integer",
                      "minimum": 1
                    },
                    "vacancyTitle": {
                      "type": "string"
                    },
                    "interviewRound": {
                      "type": "string"
                    },
                    "interviewDate": {
                      "type": "string",
                      "description": "Interview date in yyyy-MM-dd format."
                    },
                    "interviewTime": {
                      "type": "string",
                      "description": "Interview time in HH:mm format."
                    },
                    "durationMinutes": {
                      "type": "integer",
                      "minimum": 1,
                      "maximum": 480
                    },
                    "interviewerName": {
                      "type": "string"
                    },
                    "interviewerIds": {
                      "type": "array",
                      "items": {
                        "type": "integer",
                        "minimum": 1
                      }
                    },
                    "interviewType": {
                      "type": "string",
                      "enum": ["Online", "Physical"]
                    },
                    "meetingLink": {
                      "type": "string"
                    },
                    "physicalLocationId": {
                      "type": "integer",
                      "minimum": 1
                    },
                    "notes": {
                      "type": "string"
                    }
                  },
                  "required": [
                    "applicationId",
                    "candidateName",
                    "candidateEmail",
                    "vacancyId",
                    "vacancyTitle",
                    "interviewRound",
                    "interviewDate",
                    "interviewTime",
                    "interviewType"
                  ]
                }
                """;
    }

    @Override
    public ToolResult execute(
            UserContext user,
            Map<String, Object> args
    ) {
        if (args == null) {
            return ToolResult.text(
                    "Please provide the interview details."
            );
        }

        try {
            Long applicationId = requiredId(args, "applicationId");
            Long vacancyId = requiredId(args, "vacancyId");

            String candidateName = requiredText(args, "candidateName");
            String candidateEmail = requiredText(args, "candidateEmail");
            String vacancyTitle = requiredText(args, "vacancyTitle");
            String interviewRound = requiredText(args, "interviewRound");

            if (!candidateEmail.matches(
                    "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"
            )) {
                throw new IllegalArgumentException(
                        "Please provide a valid candidate email address."
                );
            }

            LocalDate interviewDate = LocalDate.parse(
                    requiredText(args, "interviewDate")
            );

            if (interviewDate.isBefore(LocalDate.now())) {
                throw new IllegalArgumentException(
                        "The interview date cannot be in the past."
                );
            }

            LocalTime interviewTime = LocalTime.parse(
                    requiredText(args, "interviewTime")
            );

            String interviewType = requiredText(args, "interviewType");

            if (!interviewType.equalsIgnoreCase("Online")
                    && !interviewType.equalsIgnoreCase("Physical")) {
                throw new IllegalArgumentException(
                        "Interview type must be Online or Physical."
                );
            }

            interviewType = interviewType.equalsIgnoreCase("Online")
                    ? "Online"
                    : "Physical";

            Integer durationMinutes = optionalInteger(
                    args, "durationMinutes"
            );

            if (durationMinutes != null
                    && (durationMinutes < 1 || durationMinutes > 480)) {
                throw new IllegalArgumentException(
                        "Interview duration must be between 1 and 480 minutes."
                );
            }

            String interviewerName = optionalText(
                    args, "interviewerName"
            );

            List<Long> interviewerIds = getInterviewerIds(args);

            String meetingLink = optionalText(args, "meetingLink");

            Long physicalLocationId = optionalId(
                    args, "physicalLocationId"
            );

            String notes = optionalText(args, "notes");

            if (interviewType.equals("Online")) {
                if (physicalLocationId != null) {
                    throw new IllegalArgumentException(
                            "A physical location ID should not be provided for an online interview."
                    );
                }
            } else {
                if (physicalLocationId == null) {
                    throw new IllegalArgumentException(
                            "A physical location ID is required for a physical interview."
                    );
                }

                if (meetingLink != null) {
                    throw new IllegalArgumentException(
                            "A meeting link should not be provided for a physical interview."
                    );
                }
            }

            Map<String, Object> payload = new LinkedHashMap<>();

            payload.put("applicationId", applicationId);
            payload.put("candidateName", candidateName);
            payload.put("candidateEmail", candidateEmail);
            payload.put("vacancyId", vacancyId);
            payload.put("vacancyTitle", vacancyTitle);
            payload.put("interviewRound", interviewRound);
            payload.put("interviewDate", interviewDate.toString());
            payload.put("interviewTime", interviewTime.toString());
            payload.put("durationMinutes", durationMinutes);
            payload.put("interviewerName", interviewerName);
            payload.put("interviewerIds", interviewerIds);
            payload.put("interviewType", interviewType);
            payload.put("meetingLink", meetingLink);
            payload.put("physicalLocationId", physicalLocationId);
            payload.put("notes", notes);

            // Validate the schedule before creating a pending action.
            JsonNode validationResponse = hrmApiClient.post(
                    Service.RECRUITMENT,
                    "/api/recruitment/interviews/validate",
                    payload,
                    user
            );

            if (validationResponse == null || validationResponse.isNull()) {
                return ToolResult.text(
                        "The Recruitment service returned an empty validation response. "
                                + "No interview confirmation was created."
                );
            }

            // Handle API responses that explicitly report validation failure.
            if (validationResponse.has("success")
                    && validationResponse.path("success").isBoolean()
                    && !validationResponse.path("success").asBoolean()) {

                return ToolResult.text(
                        "Interview validation failed. "
                                + getResponseMessage(validationResponse)
                                + " No interview confirmation was created."
                );
            }

            // Prepare confirmation only after successful validation.
            String summary = """
                    The interview schedule passed validation.

                    Please confirm the interview details:

                    Candidate: %s
                    Candidate email: %s
                    Vacancy: %s (ID: %d)
                    Application ID: %d
                    Interview round: %s
                    Date: %s
                    Time: %s
                    Duration: %s
                    Interview type: %s
                    Interviewer: %s
                    Interviewer IDs: %s
                    Meeting link: %s
                    Physical location ID: %s
                    Notes: %s

                    The interview will be created only after your confirmation.
                    """.formatted(
                    candidateName,
                    candidateEmail,
                    vacancyTitle,
                    vacancyId,
                    applicationId,
                    interviewRound,
                    interviewDate,
                    interviewTime,
                    durationMinutes == null
                            ? "Determined by assigned template"
                            : durationMinutes + " minutes",
                    interviewType,
                    interviewerName == null
                            ? "Not specified" : interviewerName,
                    interviewerIds.isEmpty()
                            ? "Not specified" : interviewerIds,
                    meetingLink == null
                            ? "Not applicable" : meetingLink,
                    physicalLocationId == null
                            ? "Not applicable" : physicalLocationId,
                    notes == null ? "Not specified" : notes
            );

            PendingAction pendingAction =
                    pendingActionService.createPendingAction(
                            user,
                            "RECRUITER",
                            "SCHEDULE_INTERVIEW",
                            payload,
                            summary
                    );

            return ToolResult.confirm(
                    summary,
                    pendingAction.getId()
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to validate this interview schedule. "
                            + "No interview confirmation was created."
            );

        } catch (RestClientResponseException exception) {
            return ToolResult.text(
                    "Interview validation failed. "
                            + extractErrorMessage(
                            exception.getResponseBodyAsString(),
                            exception.getStatusText()
                    )
                            + " No interview confirmation was created."
            );

        } catch (IllegalArgumentException exception) {
            return ToolResult.text(
                    "Some interview details are missing or invalid. "
                            + "Please check the information and try again. "
                            + "Details: " + exception.getMessage()
            );

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't validate or prepare the interview for confirmation. "
                            + "Please check the Recruitment service and try again. "
                            + "No interview confirmation was created."
            );
        }
    }

    private String getResponseMessage(JsonNode response) {

        JsonNode data = response.path("data");

        if (data.isTextual() && !data.asText().isBlank()) {
            return data.asText();
        }

        JsonNode message = response.path("message");

        if (message.isTextual() && !message.asText().isBlank()) {
            return message.asText();
        }

        return "Please check the interview details and try again.";
    }

    private String extractErrorMessage(
            String responseBody,
            String fallback
    ) {
        if (responseBody == null || responseBody.isBlank()) {
            return fallback == null || fallback.isBlank()
                    ? "Please check the interview details and try again."
                    : fallback;
        }

        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper =
                    new com.fasterxml.jackson.databind.ObjectMapper();

            JsonNode error = mapper.readTree(responseBody);

            JsonNode message = error.path("message");

            if (message.isTextual() && !message.asText().isBlank()) {
                return message.asText();
            }

            JsonNode errorMessage = error.path("error");

            if (errorMessage.isTextual()
                    && !errorMessage.asText().isBlank()) {
                return errorMessage.asText();
            }

        } catch (Exception ignored) {
            // Use the original response body when it is not JSON.
        }

        return responseBody;
    }

    private Long requiredId(
            Map<String, Object> args,
            String field
    ) {
        Long id = optionalId(args, field);

        if (id == null) {
            throw new IllegalArgumentException(
                    field + " is required."
            );
        }

        return id;
    }

    private Long optionalId(
            Map<String, Object> args,
            String field
    ) {
        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        try {
            long id = Long.parseLong(value.toString());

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

    private String requiredText(
            Map<String, Object> args,
            String field
    ) {
        String value = optionalText(args, field);

        if (value == null) {
            throw new IllegalArgumentException(
                    field + " is required."
            );
        }

        return value;
    }

    private String optionalText(
            Map<String, Object> args,
            String field
    ) {
        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        return value.toString().trim();
    }

    private Integer optionalInteger(
            Map<String, Object> args,
            String field
    ) {
        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        try {
            return Integer.valueOf(value.toString());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    field + " must be a valid integer."
            );
        }
    }

    private List<Long> getInterviewerIds(
            Map<String, Object> args
    ) {
        Object value = args.get("interviewerIds");

        if (value == null) {
            return new ArrayList<>();
        }

        if (!(value instanceof List<?> ids)) {
            throw new IllegalArgumentException(
                    "Interviewer IDs must be provided as a list."
            );
        }

        List<Long> result = new ArrayList<>();

        for (Object item : ids) {
            if (item == null) {
                continue;
            }

            try {
                long id = Long.parseLong(item.toString());

                if (id <= 0) {
                    throw new IllegalArgumentException(
                            "Interviewer IDs must be positive numbers."
                    );
                }

                result.add(id);

            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(
                        "Each interviewer ID must be a valid number."
                );
            }
        }

        return result;
    }
}
