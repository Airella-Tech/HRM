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

/** The only place a tool is ever run: permission check, execute, audit, safe errors. */
@Service
public class ToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(ToolExecutor.class);
    private static final Duration CONFIRMATION_TTL = Duration.ofMinutes(10);

    private final ToolPermissionService permissionService;
    private final AuditService auditService;
    private final PendingActionRepository pendingActionRepository;
    private final ObjectMapper objectMapper;

    public ToolExecutor(ToolPermissionService permissionService,
                        AuditService auditService,
                        PendingActionRepository pendingActionRepository,
                        ObjectMapper objectMapper) {
        this.permissionService = permissionService;
        this.auditService = auditService;
        this.pendingActionRepository = pendingActionRepository;
        this.objectMapper = objectMapper;
    }

    public ToolResult run(UserContext user, String activeArea, HrmTool tool, Map<String, Object> args) {
        boolean recruitmentTool = tool.allowedRoles().stream()
                .anyMatch(role -> role.equalsIgnoreCase("RECRUITER"));

        if (activeArea == null || activeArea.isBlank()) {
            String message = "The active area is missing. Please refresh and try again.";
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, message);
            return ToolResult.text(message);
        }

        if (recruitmentTool && !activeArea.equalsIgnoreCase("RECRUITER")) {
            String message = "This tool is only available in the Recruitment area.";
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, message);
            return ToolResult.text(message);
        }

        if (!recruitmentTool && activeArea.equalsIgnoreCase("RECRUITER")) {
            String message = "This tool is not available in the Recruitment area.";
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, message);
            return ToolResult.text(message);
        }

        if (!recruitmentTool) {
            try {
                permissionService.check(user, tool);
            } catch (ToolDeniedException ex) {
                auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, ex.getMessage());
                return ToolResult.text(ex.getMessage());
            }
    /** Runs a READ / GUIDED tool right away. */
    public ToolResult run(UserContext user, HrmTool tool, Map<String, Object> args) {
        try {
            permissionService.check(user, tool);
        } catch (ToolDeniedException ex) {
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, ex.getMessage());
            return ToolResult.text(ex.getMessage());
        }

        try {
            ToolResult result = tool.execute(user, args);
            auditService.record(user, tool.name(), args, AuditLog.Outcome.SUCCESS, null);
            return result;
        } catch (ToolDeniedException ex) {
            // The downstream service said 401/403 for this user.
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, ex.getMessage());
            return ToolResult.text(ex.getMessage());
        } catch (Exception ex) {
            log.error("Tool {} failed: {}", tool.name(), ex.getMessage());
            auditService.record(user, tool.name(), args, AuditLog.Outcome.FAILED, ex.getMessage());
            return ToolResult.text("Sorry, I couldn't complete that right now. Please try again later.");
        }
    }

    /**
     * ACTION tools are never executed here. We only check, validate and save a pending
     * action; the user must confirm it through /api/chat/confirm.
     */
    public ToolResult prepareAction(UserContext user, HrmTool tool,
                                    Map<String, Object> args, ToolRunLog runLog) {
        try {
            permissionService.check(user, tool);
        } catch (ToolDeniedException ex) {
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, ex.getMessage());
            return ToolResult.text(ex.getMessage());
        }

        if (runLog.hasPending()) {
            return ToolResult.text("Only one action can wait for confirmation at a time. "
                    + "Ask the user to confirm or cancel the first one before starting another.");
        }

        try {
            tool.validateArgs(args);
            String summary = tool.confirmationSummary(user, args);

            PendingAction pending = new PendingAction();
            pending.setUserId(user.userId());
            pending.setUserRole(user.role());
            pending.setToolName(tool.name());
            pending.setArgumentsJson(objectMapper.writeValueAsString(args));
            pending.setSummary(truncate(summary, 500));
            pending.setExpiresAt(Instant.now().plus(CONFIRMATION_TTL));
            PendingAction saved = pendingActionRepository.save(pending);

            runLog.setPending(saved.getId(), summary);
            auditService.record(user, tool.name(), args,
                    AuditLog.Outcome.CONFIRMATION_REQUESTED, summary);
            return ToolResult.confirm(summary);
        } catch (IllegalArgumentException ex) {
            auditService.record(user, tool.name(), args, AuditLog.Outcome.FAILED, ex.getMessage());
            return ToolResult.text("This can't be done: " + ex.getMessage());
        } catch (ToolDeniedException ex) {
            auditService.record(user, tool.name(), args, AuditLog.Outcome.DENIED, ex.getMessage());
            return ToolResult.text(ex.getMessage());
        } catch (Exception ex) {
            log.error("Preparing action {} failed: {}", tool.name(), ex.getMessage());
            auditService.record(user, tool.name(), args, AuditLog.Outcome.FAILED, ex.getMessage());
            return ToolResult.text("Sorry, I couldn't prepare that right now. Please try again later.");
        }
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 3) + "...";
    }
}