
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
public class ListApplicationsTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public ListApplicationsTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "list_applications";
    }

    @Override
    public String description() {
        return "Retrieve and search recruitment applications and candidate records. "
                + "Use this tool when the recruiter wants to view or find applications. "
                + "ALSO use this tool as the first lookup step when scheduling an interview "
                + "and the recruiter provides a candidate name or application ID. "
                + "Use the search parameter to find a candidate by name. "
                + "Use vacancyId to narrow results when the vacancy is known. "
                + "The results include application ID, candidate name, candidate email, "
                + "vacancy ID and vacancy title, which are needed for interview scheduling. "
                + "Do not invent application IDs or candidate details. "
                + "Do not use list_vacancies just because a vacancy title is mentioned "
                + "during interview scheduling.";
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
                      "description": "Optional vacancy ID to filter applications."
                    },
                    "status": {
                      "type": "string",
                      "description": "Optional application status: NEW, UNDER_REVIEW, SHORTLISTED, REJECTED, or INTERVIEW_SCHEDULED."
                    },
                    "search": {
                      "type": "string",
                      "description": "Optional candidate name or search text."
                    }
                  },
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        StringBuilder path = new StringBuilder(
                "/api/recruitment/applications"
        );

        List<String> queryParams = new ArrayList<>();

        Object vacancyIdValue = args.get("vacancyId");

        if (vacancyIdValue != null) {
            try {
                long vacancyId = Long.parseLong(
                        vacancyIdValue.toString()
                );

                if (vacancyId <= 0) {
                    return ToolResult.text(
                            "Please provide a valid vacancy ID."
                    );
                }

                queryParams.add("vacancyId=" + vacancyId);

            } catch (NumberFormatException exception) {
                return ToolResult.text(
                        "Please provide a valid numeric vacancy ID."
                );
            }
        }

        Object statusValue = args.get("status");

        if (statusValue != null && !statusValue.toString().isBlank()) {
            queryParams.add(
                    "status=" + URLEncoder.encode(
                            statusValue.toString().trim().toUpperCase(),
                            StandardCharsets.UTF_8
                    )
            );
        }

        Object searchValue = args.get("search");

        if (searchValue != null && !searchValue.toString().isBlank()) {
            queryParams.add(
                    "search=" + URLEncoder.encode(
                            searchValue.toString().trim(),
                            StandardCharsets.UTF_8
                    )
            );
        }

        if (!queryParams.isEmpty()) {
            path.append("?").append(String.join("&", queryParams));
        }

        try {
            JsonNode response = hrmApiClient.get(
                    Service.RECRUITMENT,
                    path.toString(),
                    user
            );

            if (response == null || response.isNull()) {
                return ToolResult.text(
                        "The Recruitment service returned an empty response."
                );
            }

            // Supports ApiResponse<List<CandidateApplicationDTO>>
            // and direct JSON arrays.
            JsonNode applications = response.isArray()
                    ? response
                    : response.path("data");

            if (!applications.isArray()) {
                return ToolResult.text(
                        "I couldn't read the application information returned by the Recruitment service."
                );
            }

            List<String> columns = List.of(
                    "Application ID",
                    "Candidate",
                    "Candidate Email",
                    "Vacancy ID",
                    "Vacancy",
                    "Department",
                    "Status",
                    "Match Score",
                    "Applied Date"
            );

            List<List<String>> rows = new ArrayList<>();

            for (JsonNode application : applications) {

                String vacancyTitle = getValue(
                        application,
                        "vacancyTitle"
                );

                if ("-".equals(vacancyTitle)) {
                    vacancyTitle = getValue(
                            application,
                            "jobTitle"
                    );
                }

                List<String> row = List.of(
                        getValue(application, "id"),
                        getValue(application, "candidateName"),
                        getValue(application, "email"),
                        getValue(application, "vacancyId"),
                        vacancyTitle,
                        getValue(application, "department"),
                        getValue(application, "status"),
                        getScore(application, "matchScore"),
                        getValue(application, "appliedDate")
                );

                rows.add(row);
            }

            ToolResult.TableData table =
                    new ToolResult.TableData(columns, rows);

            return ToolResult.table(
                    "I found " + rows.size() + " application record(s).",
                    table,
                    null
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view these applications."
            );

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve applications from the Recruitment service. "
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

    private String getScore(JsonNode node, String field) {

        JsonNode value = node.path(field);

        if (value.isMissingNode() || value.isNull()) {
            return "-";
        }

        return value.asText() + "%";
    }
}
