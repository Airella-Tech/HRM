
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
public class GetApplicationStatsTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public GetApplicationStatsTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "get_application_stats";
    }

    @Override
    public String description() {
        return "Get recruitment application statistics, including total applications "
                + "and counts by status. An optional vacancy ID can be supplied "
                + "to filter the statistics for one vacancy.";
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
                      "description": "Optional vacancy ID to filter application statistics."
                    }
                  },
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        Long vacancyId = null;

        Object vacancyIdValue = args.get("vacancyId");

        if (vacancyIdValue != null) {
            try {
                vacancyId = Long.valueOf(vacancyIdValue.toString());

                if (vacancyId <= 0) {
                    return ToolResult.text(
                            "Please provide a valid vacancy ID."
                    );
                }

            } catch (NumberFormatException exception) {
                return ToolResult.text(
                        "Please provide a valid numeric vacancy ID."
                );
            }
        }

        String path = "/api/recruitment/applications";

        if (vacancyId != null) {
            path += "?vacancyId=" + vacancyId;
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

            JsonNode applications = response.isArray()
                    ? response
                    : response.path("data");

            if (!applications.isArray()) {
                return ToolResult.text(
                        "I couldn't read the application information returned by the Recruitment service."
                );
            }

            Map<String, Integer> counts = new LinkedHashMap<>();

            counts.put("NEW", 0);
            counts.put("UNDER_REVIEW", 0);
            counts.put("SHORTLISTED", 0);
            counts.put("REJECTED", 0);
            counts.put("INTERVIEW_SCHEDULED", 0);

            int total = 0;

            for (JsonNode application : applications) {
                total++;

                String status = application.path("status")
                        .asText("UNKNOWN")
                        .toUpperCase();

                if (counts.containsKey(status)) {
                    counts.put(status, counts.get(status) + 1);
                }
            }

            List<String> columns = List.of(
                    "Application Status",
                    "Count"
            );

            List<List<String>> rows = new ArrayList<>();

            rows.add(
                    List.of(
                            "TOTAL APPLICATIONS",
                            String.valueOf(total)
                    )
            );

            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                rows.add(
                        List.of(
                                entry.getKey().replace("_", " "),
                                String.valueOf(entry.getValue())
                        )
                );
            }

            ToolResult.TableData table =
                    new ToolResult.TableData(columns, rows);

            String summary = vacancyId == null
                    ? "Here are the application statistics for your organization."
                    : "Here are the application statistics for vacancy ID "
                    + vacancyId + ".";

            return ToolResult.table(
                    summary,
                    table,
                    null
            );

        } catch (ToolDeniedException exception) {
            return ToolResult.text(
                    "You don't have permission to view application statistics."
            );

        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't retrieve application statistics from the Recruitment service. "
                            + "Please try again later."
            );
        }
    }
}
