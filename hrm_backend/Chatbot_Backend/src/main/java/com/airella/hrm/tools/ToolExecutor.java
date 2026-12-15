
package com.airella.hrm.tools;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.repository.PendingActionRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Service
public class ToolExecutor {

    private static final Logger log =
            LoggerFactory.getLogger(ToolExecutor.class);

    private static final Duration CONFIRMATION_TTL =
            Duration.ofMinutes(10);

    private final ToolPermissionService permissionService;
    private final AuditService auditService;
    private final PendingActionRepository pendingActionRepository;
    private final ObjectMapper objectMapper;

    public ToolExecutor(
            ToolPermissionService permissionService,
            AuditService auditService,
            PendingActionRepository pendingActionRepository,
            ObjectMapper objectMapper
    ) {
        this.permissionService = permissionService;
        this.auditService = auditService;
        this.pendingActionRepository = pendingActionRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Executes READ and GUIDED tools.
     * Recruitment tools are restricted to the Recruitment active area.
     */
    public ToolResult run(
            UserContext user,
            String activeArea,
            HrmTool tool,
            Map<String, Object> args
    ) {
        boolean recruitmentTool = isRecruitmentTool(tool);

        if (activeArea == null || activeArea.isBlank()) {
            return denied(
                    user, tool, args,
                    "The active area is missing. Please refresh and try again."
            );
        }

        if (recruitmentTool && !activeArea.equalsIgnoreCase("RECRUITER")) {
            return denied(
                    user, tool, args,
                    "This tool is only available in the Recruitment area."
            );
        }

        if (!recruitmentTool && activeArea.equalsIgnoreCase("RECRUITER")) {
            return denied(
                    user, tool, args,
                    "This tool is not available in the Recruitment area."
            );
        }

        if (!recruitmentTool) {
            try {
                permissionService.check(user, tool);
            } catch (ToolDeniedException ex) {
                return denied(user, tool, args, ex.getMessage());
            }
        }

        try {
            tool.validateArgs(args);

            ToolResult result = tool.execute(user, args);

            auditService.record(
                    user,
                    tool.name(),
                    args,
                    AuditLog.Outcome.SUCCESS,
                    null
            );

            return result;

        } catch (ToolDeniedException ex) {
            return denied(user, tool, args, ex.getMessage());

        } catch (IllegalArgumentException ex) {
            auditService.record(
                    user,
                    tool.name(),
                    args,
                    AuditLog.Outcome.FAILED,
                    ex.getMessage()
            );
            return ToolResult.text("This request cannot be completed: " + ex.getMessage());

        } catch (Exception ex) {
            log.error("Tool {} failed.", tool.name(), ex);

            auditService.record(
                    user,
                    tool.name(),
                    args,
                    AuditLog.Outcome.FAILED,
                    ex.getMessage()
            );

            return ToolResult.text(
                    "Sorry, I couldn't complete that right now. Please try again later."
            );
        }
    }

    /**
     * Compatibility overload for existing callers.
     */
    public ToolResult run(
            UserContext user,
            HrmTool tool,
            Map<String, Object> args
    ) {
        String area = isRecruitmentTool(tool)
                ? "RECRUITER"
                : user != null ? user.role() : null;

        return run(user, area, tool, args);
    }

    /**
     * ACTION tools are not executed immediately.
     * A pending action is saved and must be confirmed through /api/chat/confirm.
     */
    public ToolResult prepareAction(
            UserContext user,
            String activeArea,
            HrmTool tool,
            Map<String, Object> args,
            ToolRunLog runLog
    ) {
        if (activeArea == null
                || activeArea.isBlank()
                || activeArea.equalsIgnoreCase("RECRUITER")
                || isRecruitmentTool(tool)) {
            return denied(
                    user,
                    tool,
                    args,
                    "This action is not available in the selected chatbot area."
            );
        }

        try {
            permissionService.check(user, tool);
        } catch (ToolDeniedException ex) {
            return denied(user, tool, args, ex.getMessage());
        }

        if (runLog.hasPending()) {
            return ToolResult.text(
                    "Only one action can wait for confirmation at a time. "
                            + "Ask the user to confirm or cancel the first one before starting another."
            );
        }

        try {
            tool.validateArgs(args);

            String summary = tool.confirmationSummary(user, args);

            PendingAction pending = new PendingAction();
            pending.setUserId(user.userId());
            pending.setActiveArea(activeArea.toUpperCase());
            pending.setUserRole(user.role());
            pending.setActionType("TOOL_CONFIRMATION");
            pending.setPayloadJson("{}");
            pending.setToolName(tool.name());
            pending.setArgumentsJson(objectMapper.writeValueAsString(args));
            pending.setSummary(truncate(summary, 500));
            pending.setExpiresAt(Instant.now().plus(CONFIRMATION_TTL));

            PendingAction saved = pendingActionRepository.save(pending);

            runLog.setPending(saved.getId(), summary);

            auditService.record(
                    user,
                    tool.name(),
                    args,
                    AuditLog.Outcome.CONFIRMATION_REQUESTED,
                    summary
            );

            return ToolResult.confirm(summary, saved.getId());

        } catch (IllegalArgumentException ex) {
            auditService.record(
                    user,
                    tool.name(),
                    args,
                    AuditLog.Outcome.FAILED,
                    ex.getMessage()
            );
            return ToolResult.text("This action can't be prepared: " + ex.getMessage());

        } catch (Exception ex) {
            log.error("Preparing action {} failed.", tool.name(), ex);

            auditService.record(
                    user,
                    tool.name(),
                    args,
                    AuditLog.Outcome.FAILED,
                    ex.getMessage()
            );

            return ToolResult.text(
                    "Sorry, I couldn't prepare that right now. Please try again later."
            );
        }
    }

    /**
     * Compatibility overload for existing callers.
     */
    public ToolResult prepareAction(
            UserContext user,
            HrmTool tool,
            Map<String, Object> args,
            ToolRunLog runLog
    ) {
        String area = user != null ? user.role() : null;
        return prepareAction(user, area, tool, args, runLog);
    }

    private boolean isRecruitmentTool(HrmTool tool) {
        return tool.allowedRoles().stream()
                .anyMatch(role -> role.equalsIgnoreCase("RECRUITER"));
    }

    private ToolResult denied(
            UserContext user,
            HrmTool tool,
            Map<String, Object> args,
            String message
    ) {
        auditService.record(
                user,
                tool.name(),
                args,
                AuditLog.Outcome.DENIED,
                message
        );

        return ToolResult.text(message);
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }

        return value.substring(0, max - 3) + "...";
    }
}
