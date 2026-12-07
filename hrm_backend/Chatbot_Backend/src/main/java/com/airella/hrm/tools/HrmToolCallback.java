package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.Map;

/** Exposes one HrmTool to the AI, bound to the current user. Created per request. */
public class HrmToolCallback implements ToolCallback {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final HrmTool tool;
    private final UserContext user;
    private final ToolExecutor executor;
    private final ToolRunLog runLog;
    private final ObjectMapper objectMapper;

    public HrmToolCallback(HrmTool tool, UserContext user, ToolExecutor executor,
                           ToolRunLog runLog, ObjectMapper objectMapper) {
        this.tool = tool;
        this.user = user;
        this.executor = executor;
        this.runLog = runLog;
        this.objectMapper = objectMapper;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
                .name(tool.name())
                .description(tool.description())
                .inputSchema(tool.inputSchema())
                .build();
    }

    @Override
    public String call(String toolInput) {
        Map<String, Object> args = parseArgs(toolInput);
        ToolResult result = executor.run(user, tool, args);
        runLog.add(result);
        return forModel(result);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return call(toolInput);
    }

    private Map<String, Object> parseArgs(String toolInput) {
        if (toolInput == null || toolInput.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(toolInput, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    /** What the AI sees. The user sees the real table separately. */
    private String forModel(ToolResult result) {
        StringBuilder sb = new StringBuilder(result.text() == null ? "" : result.text());
        if (result.table() != null) {
            sb.append("\n(The full table is shown to the user automatically. ")
              .append("Do not repeat every row; summarise briefly.)");
        }
        return sb.toString();
    }
}