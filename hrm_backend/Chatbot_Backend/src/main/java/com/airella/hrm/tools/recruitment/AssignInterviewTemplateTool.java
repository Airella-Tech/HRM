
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
public class AssignInterviewTemplateTool implements HrmTool {

    private final PendingActionService pendingActionService;

    public AssignInterviewTemplateTool(
            PendingActionService pendingActionService) {
        this.pendingActionService = pendingActionService;
    }

    @Override
    public String name() {
        return "assign_interview_template";
    }

    @Override
    public String description() {
        return """
                Assign or reassign an interview template to a vacancy.

                Before using this tool:
                1. Ask the recruiter for the vacancy ID if it is not provided.
                2. Use list_interview_templates to display available templates.
                3. Verify that the selected template is active.
                4. Ask the recruiter to select a template using its template ID.
                5. You may use get_vacancy_interview_template to check whether
                   the vacancy already has an assigned template.

                Required information:
                - vacancyId: The vacancy ID.
                - templateId: The selected interview template ID.

                This tool only prepares the assignment for confirmation.
                Do not claim that the template has been assigned yet.
                The assignment is performed only after the recruiter explicitly
                confirms the pending action.

                The latest version of the selected template will be assigned.
                If another template is already assigned to the vacancy,
                the existing assignment will be replaced.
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
                    "vacancyId": {
                      "type": "integer",
                      "minimum": 1,
                      "description": "ID of the vacancy."
                    },
                    "templateId": {
                      "type": "integer",
                      "minimum": 1,
                      "description": "ID of the selected active interview template."
                    }
                  },
                  "required": [
                    "vacancyId",
                    "templateId"
                  ]
                }
                """;
    }

    @Override
    public ToolResult execute(
            UserContext user,
            Map<String, Object> args) {

        if (args == null || args.isEmpty()) {
            return ToolResult.text(
                    "Please provide the vacancy ID and interview template ID."
            );
        }

        try {
            Long vacancyId = getPositiveLong(args.get("vacancyId"));
            Long templateId = getPositiveLong(args.get("templateId"));

            if (vacancyId == null) {
                return ToolResult.text(
                        "A valid positive vacancy ID is required."
                );
            }

            if (templateId == null) {
                return ToolResult.text(
                        "A valid positive interview template ID is required."
                );
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("vacancyId", vacancyId);
            payload.put("templateId", templateId);

            String summary = """
                    Please confirm the interview template assignment:

                    Vacancy ID: %d
                    Selected interview template ID: %d

                    The latest version of the selected template will be assigned
                    to this vacancy.

                    If another template is already assigned, this action will
                    replace the existing assignment.

                    The assignment will only be performed after you confirm.
                    """.formatted(vacancyId, templateId);

            PendingAction pendingAction =
                    pendingActionService.createPendingAction(
                            user,
                            "RECRUITER",
                            "ASSIGN_INTERVIEW_TEMPLATE",
                            payload,
                            summary
                    );

            return ToolResult.confirm(
                    summary,
                    pendingAction.getId()
            );

        } catch (IllegalArgumentException e) {
            return ToolResult.text(
                    "Unable to prepare the template assignment: "
                            + e.getMessage()
            );

        } catch (Exception e) {
            return ToolResult.text(
                    "An error occurred while preparing the interview "
                            + "template assignment. Please try again."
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
