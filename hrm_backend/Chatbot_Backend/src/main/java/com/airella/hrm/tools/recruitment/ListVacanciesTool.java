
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ListVacanciesTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public ListVacanciesTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "list_vacancies";
    }

    @Override
    public String description() {
        return "Retrieve and display recruitment vacancy records. "
                + "Use this tool only when the recruiter explicitly wants to view, "
                + "browse, search, or list vacancies. "
                + "Do NOT use this tool just because a vacancy title or vacancy ID "
                + "is mentioned during another workflow, such as scheduling an interview, "
                + "checking an application, or managing a candidate. "
                + "For interview scheduling, follow the interview scheduling workflow.";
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
                    "status": {
                      "type": "string",
                      "description": "Optional vacancy status filter."
                    }
                  },
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        String status = args.get("status") == null
                ? null
                : args.get("status").toString();

        String path = "/api/recruitment/jobs";

        if (status != null && !status.isBlank()) {
            String encodedStatus = URLEncoder.encode(
                    status.trim().toUpperCase(),
                    StandardCharsets.UTF_8
            );

            path += "?status=" + encodedStatus;
        }

        try {
            JsonNode response = hrmApiClient.get(
                    Service.RECRUITMENT,
                    path,
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Recruitment service returned an empty response."
                );
            }

            // Recruitment API response:
            // ApiResponse<List<VacancyDTO>>
            // Vacancy records are normally inside the "data" property.
            // Direct JSON arrays are also supported.
            JsonNode vacancies = response.isArray()
                    ? response
                    : response.path("data");

            if (!vacancies.isArray()) {
                return ToolResult.text(
                        "I couldn't read the vacancy information returned by the Recruitment service."
                );
            }

            List<String> columns = List.of(
                    "ID",
                    "Job Title",
                    "Department",
                    "Job Type",
                    "Vacancies",
                    "Experience",
                    "Deadline",
                    "Status"
            );

            List<List<String>> rows = new ArrayList<>();

            for (JsonNode vacancy : vacancies) {

                List<String> row = List.of(
                        getValue(vacancy, "id"),
                        getValue(vacancy, "title"),
                        getValue(vacancy, "department"),
                        getValue(vacancy, "jobType"),
                        getValue(vacancy, "vacancyCount"),
                        getValue(vacancy, "experienceLevel"),
                        getValue(vacancy, "deadline"),
                        getValue(vacancy, "status")
                );

                rows.add(row);
            }

            ToolResult.TableData table =
                    new ToolResult.TableData(columns, rows);

            return ToolResult.table(
                    "I found " + rows.size() + " vacancy record(s).",
                    table,
                    null
            );

        } catch (ToolDeniedException exception) {

            return ToolResult.text(
                    "You don't have permission to view these vacancies."
            );

        } catch (Exception exception) {

            return ToolResult.text(
                    "I couldn't retrieve vacancies from the Recruitment service. "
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
