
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
public class GetOfferStatusTool implements HrmTool {

    private final HrmApiClient hrmApiClient;

    public GetOfferStatusTool(HrmApiClient hrmApiClient) {
        this.hrmApiClient = hrmApiClient;
    }

    @Override
    public String name() {
        return "get_offer_status";
    }

    @Override
    public String description() {
        return "Retrieve job offers and their current statuses. "
                + "An optional status filter can be supplied. "
                + "Use this tool when the user asks to view, find, or check job offers.";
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
                      "description": "Optional offer status filter. Allowed values: DRAFT, SENT, PENDING, ACCEPTED, REJECTED, WITHDRAWN. Leave empty to retrieve all job offers."
                    }
                  },
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {

        Object statusValue = args.get("status");

        String status = statusValue == null
                ? null
                : statusValue.toString().trim();

        String path = "/api/recruitment/job-offers";

        if (status != null && !status.isBlank()) {

            String normalizedStatus = status.toUpperCase();

            List<String> allowedStatuses = List.of(
                    "DRAFT",
                    "SENT",
                    "PENDING",
                    "ACCEPTED",
                    "REJECTED",
                    "WITHDRAWN"
            );

            if (!allowedStatuses.contains(normalizedStatus)) {
                return ToolResult.text(
                        "Invalid offer status. Please use DRAFT, SENT, PENDING, "
                                + "ACCEPTED, REJECTED, or WITHDRAWN."
                );
            }

            String encodedStatus = URLEncoder.encode(
                    normalizedStatus,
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

            // Supports ApiResponse<List<JobOfferDTO>>
            // and direct JSON array responses.
            JsonNode offers = response.isArray()
                    ? response
                    : response.path("data");

            if (!offers.isArray()) {
                return ToolResult.text(
                        "I couldn't read the job offer information returned by the Recruitment service."
                );
            }

            if (offers.isEmpty()) {
                return ToolResult.text(
                        "No job offers were found for the requested status."
                );
            }

            List<String> columns = List.of(
                    "Offer ID",
                    "Candidate",
                    "Job Title",
                    "Department",
                    "Employment Type",
                    "Start Date",
                    "Expiry Date",
                    "Status"
            );

            List<List<String>> rows = new ArrayList<>();

            for (JsonNode offer : offers) {

                List<String> row = List.of(
                        getValue(offer, "id"),
                        getValue(offer, "candidateName"),
                        getValue(offer, "jobTitle"),
                        getValue(offer, "department"),
                        getValue(offer, "employmentType"),
                        getValue(offer, "startDate"),
                        getValue(offer, "expiryDate"),
                        getValue(offer, "status")
                );

                rows.add(row);
            }

            ToolResult.TableData table =
                    new ToolResult.TableData(columns, rows);

            return ToolResult.table(
                    "I found " + rows.size() + " job offer record(s).",
                    table,
                    null
            );

        } catch (ToolDeniedException exception) {

            return ToolResult.text(
                    "You don't have permission to view these job offers."
            );

        } catch (Exception exception) {

            return ToolResult.text(
                    "I couldn't retrieve job offers from the Recruitment service. "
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
