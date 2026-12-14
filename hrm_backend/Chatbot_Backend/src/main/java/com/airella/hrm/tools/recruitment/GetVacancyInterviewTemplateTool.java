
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

import java.util.Map;
import java.util.Set;

@Component
public class GetVacancyInterviewTemplateTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public GetVacancyInterviewTemplateTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "get_vacancy_interview_template";
    }

    @Override
    public String description() {
        return "Retrieve the interview template currently assigned to a specific vacancy. "
                + "Use this tool when the user asks which interview template is assigned to a vacancy. "
                + "The vacancy ID is required. Do not guess a vacancy ID.";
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
                    "vacancyId": {
                      "type": "integer",
                      "description": "The ID of the vacancy to check."
                    }
                  },
                  "required": ["vacancyId"]
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        try {
            Long vacancyId = getVacancyId(args);

            if (vacancyId == null || vacancyId <= 0) {
                return ToolResult.text(
                        "Please provide a valid vacancy ID."
                );
            }

            JsonNode response = hrmApiClient.get(
                    Service.RECRUITMENT,
                    "/api/recruitment/interview-templates/vacancies/" + vacancyId,
                    user
            );

            // The Recruitment API returns HTTP 204 when no template
            // is assigned. A null response is also handled here.
            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "No interview template is currently assigned to vacancy ID "
                                + vacancyId + "."
                );
            }

            // Supports ApiResponse<VacancyInterviewTemplateResponseDTO>
            // and direct VacancyInterviewTemplateResponseDTO.
            JsonNode assignment = response.has("data")
                    ? response.path("data")
                    : response;

            if (!assignment.isObject() || assignment.isEmpty()) {
                return ToolResult.text(
                        "No interview template is currently assigned to vacancy ID "
                                + vacancyId + "."
                );
            }

            StringBuilder result = new StringBuilder();

            result.append("**Assigned Interview Template**\n\n");

            appendField(result, "Assignment ID", assignment, "assignmentId");
            appendField(result, "Vacancy ID", assignment, "vacancyId");
            appendField(result, "Template ID", assignment, "templateId");
            appendField(result, "Template Name", assignment, "templateName");
            appendField(result, "Template Version ID", assignment, "templateVersionId");
            appendField(result, "Version Number", assignment, "versionNumber");
            appendField(result, "Assigned At", assignment, "assignedAt");
            appendField(result, "Assigned By (User ID)", assignment, "assignedBy");

            return ToolResult.text(result.toString());

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view the interview template assigned to this vacancy."
            );

        } catch (IllegalArgumentException exception) {
            return ToolResult.text(exception.getMessage());

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve the assigned interview template from the Recruitment service. "
                            + "Please try again later."
            );
        }
    }

    private Long getVacancyId(Map<String, Object> args) {

        Object value = args.get("vacancyId");

        if (value == null) {
            throw new IllegalArgumentException(
                    "Please provide the vacancy ID."
            );
        }

        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "The vacancy ID must be a valid number."
            );
        }
    }

    private void appendField(
            StringBuilder result,
            String label,
            JsonNode node,
            String field
    ) {
        result.append("**")
                .append(label)
                .append(":** ")
                .append(getValue(node, field))
                .append("\n");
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
