package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import java.util.Map;
import java.util.Set;

public interface HrmTool {
    String name();                 // e.g. "list_pending_leaves"
    String description();          // the AI reads this to choose the tool
    RiskLevel risk();
    Set<String> allowedRoles();    // ADMIN, HR_MANAGER, EMPLOYEE
    ToolResult execute(UserContext user, Map<String, Object> args);

    /** JSON schema of the arguments the AI may pass. Default: no arguments. */
    default String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{}}";
    }
}