package com.airella.hrm.tools;

import org.springframework.stereotype.Service;

import com.airella.hrm.security.UserContext;

/** Decides if this user may run this tool. Called before EVERY tool execution. */
@Service
public class ToolPermissionService {

    public void check(UserContext user, HrmTool tool) {
        if (!ToolRegistry.roleAllowed(tool, user)) {
            throw new ToolDeniedException(
                    "You don't have permission to use '" + tool.name() + "'.");
        }
    }
}