package com.airella.hrm.tools;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.airella.hrm.security.UserContext;

/** Holds every tool. Spring injects all HrmTool beans automatically. */
@Component
public class ToolRegistry {

    private final Map<String, HrmTool> tools;

    public ToolRegistry(List<HrmTool> toolBeans) {
        this.tools = toolBeans.stream()
                .collect(Collectors.toMap(HrmTool::name, Function.identity()));
    }

    public Optional<HrmTool> find(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    /** Only the tools this user's role may use, so the AI never even sees the rest. */
    public List<HrmTool> toolsFor(UserContext user, String activeArea) {
        if (user == null || activeArea == null || activeArea.isBlank()) {
            return List.of();
        }

        String area = activeArea.trim().toUpperCase();

        return tools.values().stream()
                .filter(tool -> {
                    boolean recruitmentTool = tool.allowedRoles().stream()
                            .anyMatch(role -> role.equalsIgnoreCase("RECRUITER"));

                    if ("RECRUITER".equals(area)) {
                        return recruitmentTool;
                    }

                    return !recruitmentTool && roleAllowed(tool, user);
                })
                .toList();
    }

    static boolean roleAllowed(HrmTool tool, UserContext user) {
        for (String role : tool.allowedRoles()) {
            if (user.hasRole(role)) {
                return true;
            }
        }
        return false;
    }
}