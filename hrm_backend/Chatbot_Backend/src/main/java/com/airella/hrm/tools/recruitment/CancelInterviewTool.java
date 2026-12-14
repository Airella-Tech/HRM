
package com.airella.hrm.tools.recruitment;

import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.PendingActionService;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Component
public class CancelInterviewTool implements HrmTool {

    private final PendingActionService pendingActionService;

    public CancelInterviewTool(
            PendingActionService pendingActionService) {
        this.pendingActionService = pendingActionService;
    }

    @Override
    public String name() {
        return "cancel_interview";
    }

    @Override
    public String description() {
        return """
                Prepare cancellation of an existing interview.

                Before using this tool:
                1. Ask the recruiter for the interview ID if not provided.
                2. Use get_interview_details to retrieve the interview.
                3. Display the candidate, vacancy, round, date, time and status.
                4. Ask the recruiter whether they want to cancel this interview.
                5. Only prepare cancellation after the recruiter agrees.

                This tool requires explicit confirmation before cancellation.
                Do not cancel or claim that the interview is cancelled yet.

                Completed interviews cannot be cancelled through the backend.
                Cancellation is performed only after the recruiter confirms.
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
                    "interviewId": {
                      "type": "integer",
                      "minimum": 1,
                      "description": "ID of the interview to cancel."
                    }
                  },
                  "required": ["interviewId"]
                }
                """;
    }

    @Override
    public ToolResult execute(
            UserContext user,
            Map<String, Object> args) {

        if (args == null || args.isEmpty()) {
            return ToolResult.text(
                    "Please provide the interview ID."
            );
        }

        try {
            Long interviewId = getPositiveLong(
                    args.get("interviewId")
            );

            if (interviewId == null) {
                return ToolResult.text(
                        "A valid positive interview ID is required."
                );
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("interviewId", interviewId);

            String summary = """
                    Please confirm the interview cancellation.

                    Interview ID: %d
                    New status: Cancelled

                    The interview will be marked as Cancelled.
                    The candidate and relevant users may receive
                    cancellation notifications.

                    This operation will only happen after you confirm.
                    """.formatted(interviewId);

            PendingAction pendingAction =
                    pendingActionService.createPendingAction(
                            user,
                            "RECRUITER",
                            "CANCEL_INTERVIEW",
                            payload,
                            summary
                    );

            return ToolResult.confirm(
                    summary,
                    pendingAction.getId()
            );

        } catch (IllegalArgumentException e) {
            return ToolResult.text(
                    "Unable to prepare interview cancellation: "
                            + e.getMessage()
            );

        } catch (Exception e) {
            return ToolResult.text(
                    "An error occurred while preparing interview cancellation. "
                            + "Please try again."
            );
        }
    }

    private Long getPositiveLong(Object value) {

        if (value == null) {
            return null;
        }

        try {
            long result = Long.parseLong(value.toString());
            return result > 0 ? result : null;

        } catch (NumberFormatException e) {
            return null;
        }
    }
}
