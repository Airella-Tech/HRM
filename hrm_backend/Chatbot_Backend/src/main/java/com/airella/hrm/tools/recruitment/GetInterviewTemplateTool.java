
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
public class GetInterviewTemplateTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public GetInterviewTemplateTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "get_interview_template";
    }

    @Override
    public String description() {
        return "Retrieve the full details of a specific interview template using its template ID. "
                + "Use this tool when the user asks about a particular interview template, "
                + "including its rounds, durations, and evaluation criteria. "
                + "The template ID is required. Do not guess a template ID.";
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
                    "templateId": {
                      "type": "integer",
                      "description": "The ID of the interview template to retrieve."
                    }
                  },
                  "required": ["templateId"]
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        try {
            Long templateId = getTemplateId(args);

            if (templateId == null || templateId <= 0) {
                return ToolResult.text(
                        "Please provide a valid interview template ID."
                );
            }

            JsonNode response = hrmApiClient.get(
                    Service.RECRUITMENT,
                    "/api/recruitment/interview-templates/" + templateId,
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Recruitment service returned an empty response."
                );
            }

            // Supports ApiResponse<InterviewTemplateResponseDTO>
            // and direct InterviewTemplateResponseDTO.
            JsonNode template = response.has("data")
                    ? response.path("data")
                    : response;

            if (!template.isObject() || template.isEmpty()) {
                return ToolResult.text(
                        "I couldn't find interview template ID "
                                + templateId + "."
                );
            }

            StringBuilder result = new StringBuilder();

            result.append("**Interview Template Details**\n\n");
            appendField(result, "Template ID", template, "templateId");
            appendField(result, "Name", template, "name");
            appendField(result, "Description", template, "description");
            appendField(result, "Active", template, "active");
            appendField(result, "Version ID", template, "versionId");
            appendField(result, "Version Number", template, "versionNumber");
            appendField(result, "Version Created At", template, "versionCreatedAt");

            JsonNode rounds = template.path("rounds");

            result.append("\n**Interview Rounds**\n\n");

            if (!rounds.isArray() || rounds.isEmpty()) {
                result.append("No interview rounds are configured.\n");
            } else {
                for (JsonNode round : rounds) {

                    result.append("**")
                            .append(getValue(round, "roundOrder"))
                            .append(". ")
                            .append(getValue(round, "roundName"))
                            .append("**\n");

                    result.append("- Duration: ")
                            .append(getValue(round, "durationMinutes"))
                            .append(" minutes\n");

                    JsonNode criteria = round.path("criteria");

                    result.append("- Evaluation Criteria:\n");

                    if (!criteria.isArray() || criteria.isEmpty()) {
                        result.append("  - No criteria configured.\n");
                    } else {
                        for (JsonNode criterion : criteria) {
                            result.append("  - **")
                                    .append(getValue(criterion, "criteriaName"))
                                    .append("**\n");

                            result.append("    - Key: ")
                                    .append(getValue(criterion, "criteriaKey"))
                                    .append("\n");

                            result.append("    - Description: ")
                                    .append(getValue(criterion, "description"))
                                    .append("\n");

                            result.append("    - Required: ")
                                    .append(getValue(criterion, "required"))
                                    .append("\n");
                        }
                    }

                    result.append("\n");
                }
            }

            return ToolResult.text(result.toString());

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view this interview template."
            );

        } catch (IllegalArgumentException exception) {
            return ToolResult.text(exception.getMessage());

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve the interview template details from the Recruitment service. "
                            + "Please try again later."
            );
        }
    }

    private Long getTemplateId(Map<String, Object> args) {

        Object value = args.get("templateId");

        if (value == null) {
            throw new IllegalArgumentException(
                    "Please provide the interview template ID."
            );
        }

        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "The interview template ID must be a valid number."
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
