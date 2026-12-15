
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
import java.util.Map;
import java.util.Set;

@Component
public class ListMyInterviewsTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public ListMyInterviewsTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "list_my_interviews";
    }

    @Override
    public String description() {
        return "Retrieve interviews assigned to the authenticated interviewer. "
                + "Use this tool when the user asks about their assigned interviews, "
                + "upcoming interviews, interview schedules, or interview assignments.";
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
                    "/api/recruitment/interviews/assigned-to-me",
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Recruitment service returned an empty response."
                );
            }

            // Supports ApiResponse<List<InterviewDTO>>
            // and direct JSON arrays.
            JsonNode interviews = response.isArray()
                    ? response
                    : response.path("data");

            if (!interviews.isArray()) {
                return ToolResult.text(
                        "I couldn't read the assigned interview information returned by the Recruitment service."
                );
            }

            List<String> columns = List.of(
                    "Interview ID",
                    "Candidate",
                    "Vacancy",
                    "Interview Round",
                    "Date",
                    "Time",
                    "Interviewer",
                    "Type",
                    "Status"
            );

            List<List<String>> rows = new ArrayList<>();

            for (JsonNode interview : interviews) {

                List<String> row = List.of(
                        getValue(interview, "id"),
                        getValue(interview, "candidateName"),
                        getValue(interview, "vacancyTitle"),
                        getValue(interview, "interviewRound"),
                        getValue(interview, "interviewDate"),
                        getValue(interview, "interviewTime"),
                        getValue(interview, "interviewerName"),
                        getValue(interview, "interviewType"),
                        getValue(interview, "status")
                );

                rows.add(row);
            }

            ToolResult.TableData table =
                    new ToolResult.TableData(columns, rows);

            return ToolResult.table(
                    "I found " + rows.size()
                            + " interview(s) assigned to you.",
                    table,
                    null
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view assigned interviews."
            );

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve your assigned interviews from the Recruitment service. "
                            + "Please try again later."
            );
        }
    }

    private String getValue(JsonNode node, String field) {

        JsonNode value = node.path(field);

        if (value.isMissingNode() || value.isNull()) {
            return "-";
        }

        return value.asText("-");
    }
}
