
package com.airella.hrm.tools.recruitment;

import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.PendingActionService;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class CreateVacancyTool implements HrmTool {

    private final PendingActionService pendingActionService;

    public CreateVacancyTool(
            PendingActionService pendingActionService
    ) {
        this.pendingActionService = pendingActionService;
    }

    @Override
    public String name() {
        return "create_vacancy";
    }

    @Override
    public String description() {
        return """
                Prepare a new recruitment vacancy draft.
                Use this tool when a recruiter wants to create or add a new vacancy.
                Collect the required details from the user before calling this tool:
                title, department, jobType, vacancyCount, description,
                qualifications and deadline.
                Optional details are requiredSkills, experienceLevel,
                salaryMin and salaryMax.
                The deadline must be a future date in yyyy-MM-dd format.
                This tool DOES NOT create the vacancy immediately.
                It saves the details as a pending action and asks the user
                to confirm. The vacancy is created only after explicit confirmation.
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
                    "title": {
                      "type": "string",
                      "description": "Job title, maximum 120 characters."
                    },
                    "department": {
                      "type": "string",
                      "description": "Department, maximum 100 characters."
                    },
                    "jobType": {
                      "type": "string",
                      "description": "Employment type, maximum 40 characters."
                    },
                    "vacancyCount": {
                      "type": "integer",
                      "minimum": 1,
                      "description": "Number of available positions."
                    },
                    "description": {
                      "type": "string",
                      "description": "Job description."
                    },
                    "qualifications": {
                      "type": "string",
                      "description": "Required qualifications."
                    },
                    "requiredSkills": {
                      "type": "array",
                      "items": {
                        "type": "string",
                        "maxLength": 60
                      },
                      "description": "Optional list of required skills."
                    },
                    "experienceLevel": {
                      "type": "string",
                      "description": "Optional experience level, maximum 50 characters."
                    },
                    "salaryMin": {
                      "type": "number",
                      "minimum": 0
                    },
                    "salaryMax": {
                      "type": "number",
                      "minimum": 0
                    },
                    "deadline": {
                      "type": "string",
                      "description": "Application deadline in yyyy-MM-dd format."
                    }
                  },
                  "required": [
                    "title",
                    "department",
                    "jobType",
                    "vacancyCount",
                    "description",
                    "qualifications",
                    "deadline"
                  ]
                }
                """;
    }

    @Override
    public ToolResult execute(
            UserContext user,
            Map<String, Object> args
    ) {
        if (args == null) {
            return ToolResult.text(
                    "Please provide the vacancy details."
            );
        }

        try {
            String title = requiredText(args, "title", 120);
            String department = requiredText(args, "department", 100);
            String jobType = requiredText(args, "jobType", 40);
            String description = requiredText(args, "description", Integer.MAX_VALUE);
            String qualifications = requiredText(args, "qualifications", Integer.MAX_VALUE);

            int vacancyCount = Integer.parseInt(
                    args.get("vacancyCount").toString()
            );

            if (vacancyCount < 1) {
                return ToolResult.text(
                        "The vacancy count must be at least 1."
                );
            }

            LocalDate deadline = LocalDate.parse(
                    requiredText(args, "deadline", 10)
            );

            if (!deadline.isAfter(LocalDate.now())) {
                return ToolResult.text(
                        "The application deadline must be a future date."
                );
            }

            Map<String, Object> payload = new LinkedHashMap<>();

            payload.put("title", title);
            payload.put("department", department);
            payload.put("jobType", jobType);
            payload.put("vacancyCount", vacancyCount);
            payload.put("description", description);
            payload.put("qualifications", qualifications);
            payload.put("requiredSkills", getSkills(args));
            payload.put("experienceLevel", optionalText(args, "experienceLevel", 50));
            payload.put("salaryMin", optionalMoney(args, "salaryMin"));
            payload.put("salaryMax", optionalMoney(args, "salaryMax"));
            payload.put("deadline", deadline.toString());

            BigDecimal salaryMin = (BigDecimal) payload.get("salaryMin");
            BigDecimal salaryMax = (BigDecimal) payload.get("salaryMax");

            if (salaryMin != null && salaryMax != null
                    && salaryMax.compareTo(salaryMin) < 0) {
                return ToolResult.text(
                        "Maximum salary cannot be lower than minimum salary."
                );
            }

            String summary = """
                    Please confirm the new vacancy details:

                    Job title: %s
                    Department: %s
                    Employment type: %s
                    Number of vacancies: %d
                    Experience level: %s
                    Minimum salary: %s
                    Maximum salary: %s
                    Application deadline: %s

                    Description: %s

                    Qualifications: %s

                    Required skills: %s

                    The vacancy will be created as a DRAFT.
                    No vacancy will be created until you confirm.
                    """.formatted(
                    title,
                    department,
                    jobType,
                    vacancyCount,
                    payload.get("experienceLevel") == null
                            ? "Not specified" : payload.get("experienceLevel"),
                    salaryMin == null ? "Not specified" : salaryMin,
                    salaryMax == null ? "Not specified" : salaryMax,
                    deadline,
                    description,
                    qualifications,
                    String.join(", ", getSkills(args))
            );

            PendingAction pendingAction =
                    pendingActionService.createPendingAction(
                            user,
                            "RECRUITER",
                            "CREATE_VACANCY",
                            payload,
                            summary
                    );

            return ToolResult.confirm(
                    summary,
                    pendingAction.getId()
            );

        } catch (IllegalArgumentException exception) {
            return ToolResult.text(
                    "Some vacancy details are missing or invalid. "
                            + "Please check the information and try again. "
                            + "Details: " + exception.getMessage()
            );
        } catch (Exception exception) {
            return ToolResult.text(
                    "I couldn't prepare the vacancy for confirmation. "
                            + "Please try again."
            );
        }
    }

    private String requiredText(
            Map<String, Object> args,
            String field,
            int maxLength
    ) {
        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException(
                    field + " is required."
            );
        }

        String text = value.toString().trim();

        if (text.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " exceeds the maximum allowed length."
            );
        }

        return text;
    }

    private String optionalText(
            Map<String, Object> args,
            String field,
            int maxLength
    ) {
        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        String text = value.toString().trim();

        if (text.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " exceeds the maximum allowed length."
            );
        }

        return text;
    }

    private BigDecimal optionalMoney(
            Map<String, Object> args,
            String field
    ) {
        Object value = args.get(field);

        if (value == null || value.toString().isBlank()) {
            return null;
        }

        BigDecimal amount = new BigDecimal(value.toString());

        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(
                    field + " cannot be negative."
            );
        }

        return amount;
    }

    private List<String> getSkills(Map<String, Object> args) {
        Object value = args.get("requiredSkills");

        if (!(value instanceof List<?> skills)) {
            return new ArrayList<>();
        }

        List<String> result = new ArrayList<>();

        for (Object skill : skills) {
            if (skill == null || skill.toString().isBlank()) {
                continue;
            }

            String text = skill.toString().trim();

            if (text.length() > 60) {
                throw new IllegalArgumentException(
                        "Each required skill must be 60 characters or fewer."
                );
            }

            result.add(text);
        }

        return result;
    }
}
