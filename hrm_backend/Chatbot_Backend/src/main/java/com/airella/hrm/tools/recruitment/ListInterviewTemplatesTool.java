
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
import java.util.List;
import java.util.Set;
import java.util.Map;


@Component
public class ListInterviewTemplatesTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public ListInterviewTemplatesTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "list_interview_templates";
    }

    @Override
    public String description() {
        return "Retrieve interview templates available in the Recruitment system. "
                + "Use this tool when the user asks to list, browse, or view available interview templates. "
                + "The result includes template names, descriptions, active status, versions, rounds, and criteria.";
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
                  "properties": {},
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        try {
            JsonNode response = hrmApiClient.get(
                    Service.RECRUITMENT,
                    "/api/recruitment/interview-templates",
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Recruitment service returned an empty response."
                );
            }

            // Supports ApiResponse<List<InterviewTemplateResponseDTO>>
            // and direct JSON arrays.
            JsonNode templates = response.isArray()
                    ? response
                    : response.path("data");

            if (!templates.isArray()) {
                return ToolResult.text(
                        "I couldn't read the interview templates returned by the Recruitment service."
                );
            }

            if (templates.isEmpty()) {
                return ToolResult.text(
                        "There are currently no interview templates available."
                );
            }

            List<String> columns = List.of(
                    "Template ID",
                    "Template Name",
                    "Description",
                    "Active",
                    "Version",
                    "Interview Rounds"
            );

            List<List<String>> rows = new ArrayList<>();

            for (JsonNode template : templates) {

                rows.add(List.of(
                        getValue(template, "templateId"),
                        getValue(template, "name"),
                        getValue(template, "description"),
                        getValue(template, "active"),
                        getValue(template, "versionNumber"),
                        getRoundSummary(template.path("rounds"))
                ));
            }

            ToolResult.TableData table =
                    new ToolResult.TableData(columns, rows);

            return ToolResult.table(
                    "I found " + rows.size()
                            + " interview template(s). "
                            + "Use a template ID to view its full details.",
                    table,
                    null
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view interview templates."
            );

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve interview templates from the Recruitment service. "
                            + "Please try again later."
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

    private String getRoundSummary(JsonNode rounds) {

        if (!rounds.isArray() || rounds.isEmpty()) {
            return "-";
        }

        List<String> roundNames = new ArrayList<>();

        for (JsonNode round : rounds) {
            String roundName = getValue(round, "roundName");
            String duration = getValue(round, "durationMinutes");

            roundNames.add(
                    roundName + " (" + duration + " min)"
            );
        }

        return String.join(", ", roundNames);
    }
}
