package com.airella.hrm.tools;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

/** The only place a tool is ever run: permission check, execute, audit, safe errors. */
@Service
public class ToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(ToolExecutor.class);

    private final ToolPermissionService permissionService;
    private final AuditService auditService;

    public ToolExecutor(ToolPermissionService permissionService, AuditService auditService) {
        this.permissionService = permissionService;
        this.auditService = auditService;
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
}