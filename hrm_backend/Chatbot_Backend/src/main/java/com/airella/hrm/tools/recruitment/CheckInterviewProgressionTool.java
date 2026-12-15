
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
public class CheckInterviewProgressionTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public CheckInterviewProgressionTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "check_interview_progression";
    }

    @Override
    public String description() {
        return "Check whether a candidate can proceed to the next interview "
                + "round. Search by candidate name instead of asking the recruiter "
                + "for an application ID or interview ID. If multiple applications "
                + "match the candidate name, show the available vacancy names and "
                + "ask the recruiter to specify the vacancy. Then search again "
                + "using both candidate name and vacancy title. Only proceed when "
                + "exactly one application matches. This tool is read-only.";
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
                    "candidateName": {
                      "type": "string",
                      "description": "Candidate's full or partial name."
                    },
                    "vacancyTitle": {
                      "type": "string",
                      "description": "Optional vacancy title used to distinguish applications belonging to candidates with the same name."
                    }
                  },
                  "required": ["candidateName"]
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        try {
            String candidateName = getRequiredText(args, "candidateName");
            String vacancyTitle = getOptionalText(args, "vacancyTitle");

            JsonNode applications = searchApplications(
                    user,
                    candidateName
            );

            if (applications == null || !applications.isArray()) {
                return ToolResult.text(
                        "I couldn't retrieve candidate applications from "
                                + "the Recruitment service."
                );
            }

            List<JsonNode> matches = new ArrayList<>();

            for (JsonNode application : applications) {

                String actualName = getValue(
                        application,
                        "candidateName"
                );

                // Verify the candidate name instead of trusting the
                // Recruitment API's general search matches.
                if (!containsIgnoreCase(actualName, candidateName)) {
                    continue;
                }

                String actualVacancy = getVacancyTitle(application);

                // Apply vacancy clarification when provided.
                if (!vacancyTitle.isBlank()
                        && !containsIgnoreCase(actualVacancy, vacancyTitle)) {
                    continue;
                }

                matches.add(application);
            }

            if (matches.isEmpty()) {
                return ToolResult.text(
                        "I couldn't find an application for candidate "
                                + candidateName
                                + (vacancyTitle.isBlank()
                                ? "."
                                : " in the " + vacancyTitle + " vacancy.")
                );
            }

            if (matches.size() > 1) {
                return buildCandidateSelection(matches, candidateName);
            }

            JsonNode selectedApplication = matches.get(0);

            Long applicationId = getApplicationId(selectedApplication);

            if (applicationId == null || applicationId <= 0) {
                return ToolResult.text(
                        "I found the candidate, but couldn't retrieve "
                                + "a valid application ID."
                );
            }

            return checkProgression(
                    user,
                    applicationId
            );

        } catch (ToolDeniedException exception) {

            return ToolResult.text(
                    "You don't have permission to check interview progression."
            );

        } catch (IllegalArgumentException exception) {

            return ToolResult.text(exception.getMessage());

        } catch (Exception exception) {

            return ToolResult.text(
                    "I couldn't check interview progression from the "
                            + "Recruitment service. Please try again later."
            );
        }
    }

    private JsonNode searchApplications(
            UserContext user,
            String candidateName
    ) {

        String encodedName = URLEncoder.encode(
                candidateName,
                StandardCharsets.UTF_8
        );

        JsonNode response = hrmApiClient.get(
                Service.RECRUITMENT,
                "/api/recruitment/applications?search=" + encodedName,
                user
        );

        if (response == null || response.isNull()) {
            return null;
        }

        return response.isArray()
                ? response
                : response.path("data");
    }

    private ToolResult buildCandidateSelection(
            List<JsonNode> matches,
            String candidateName
    ) {

        List<String> columns = List.of(
                "Option",
                "Candidate",
                "Vacancy",
                "Applied Date"
        );

        List<List<String>> rows = new ArrayList<>();

        for (int i = 0; i < matches.size(); i++) {

            JsonNode application = matches.get(i);

            rows.add(List.of(
                    String.valueOf(i + 1),
                    getValue(application, "candidateName"),
                    getVacancyTitle(application),
                    getValue(application, "appliedDate")
            ));
        }

        ToolResult.TableData table =
                new ToolResult.TableData(columns, rows);

        return ToolResult.table(
                "I found multiple applications for "
                        + candidateName
                        + ". Please specify the vacancy title so I can "
                        + "identify the correct application before checking progression.",
                table,
                null
        );
    }

    private ToolResult checkProgression(
            UserContext user,
            Long applicationId
    ) {

        JsonNode response = hrmApiClient.get(
                Service.RECRUITMENT,
                "/api/recruitment/interviews/progression/" + applicationId,
                user
        );

        JsonNode data = response == null
                ? null
                : response.has("data")
                ? response.path("data")
                : response;

        if (data == null || !data.isObject()) {
            return ToolResult.text(
                    "I couldn't retrieve the interview progression result."
            );
        }

        JsonNode canProceedNode = data.path("canProceed");

        if (!canProceedNode.isBoolean()) {
            return ToolResult.text(
                    "The Recruitment service returned an incomplete "
                            + "progression result."
            );
        }

        boolean canProceed = canProceedNode.asBoolean();

        return ToolResult.text(
                "Interview progression check\n\n"
                        + "**Candidate:** "
                        + getValue(data, "candidateName") + "\n"
                        + "**Vacancy:** "
                        + getValue(data, "vacancyTitle") + "\n"
                        + "**Current Round:** "
                        + getValue(data, "currentRound") + "\n"
                        + "**Next Round:** "
                        + getValue(data, "nextRound") + "\n"
                        + "**Progression:** "
                        + (canProceed
                        ? "Eligible to proceed"
                        : "Not eligible to proceed")
                        + "\n\n"
                        + "**Reason:** "
                        + getValue(data, "message")
        );
    }

    private String getRequiredText(
            Map<String, Object> args,
            String field
    ) {

        String value = getOptionalText(args, field);

        if (value.isBlank()) {
            throw new IllegalArgumentException(
                    "Please provide the candidate's name."
            );
        }

        return value;
    }

    private String getOptionalText(
            Map<String, Object> args,
            String field
    ) {

        Object value = args.get(field);

        return value == null
                ? ""
                : value.toString().trim();
    }

    private Long getApplicationId(JsonNode application) {

        JsonNode value = application.path("id");

        if (value.isMissingNode()
                || value.isNull()
                || !value.canConvertToLong()) {
            return null;
        }

        return value.asLong();
    }

    private String getVacancyTitle(JsonNode application) {

        String title = getValue(application, "vacancyTitle");

        return "-".equals(title)
                ? getValue(application, "jobTitle")
                : title;
    }

    private boolean containsIgnoreCase(
            String actual,
            String search
    ) {

        return actual != null
                && !actual.equals("-")
                && actual.toLowerCase().contains(search.toLowerCase());
    }

    private String getValue(JsonNode node, String field) {

        JsonNode value = node.path(field);

        if (value.isMissingNode()
                || value.isNull()
                || value.asText().isBlank()) {
            return "-";
        }

        return value.asText("-");
    }
}
