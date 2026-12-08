package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.Map;

/** Exposes one HrmTool to the AI, bound to the current user. Created per request. */
public class HrmToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(HrmToolCallback.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final String SERIALIZATION_FALLBACK_JSON =
            "{\"result\":\"Tool executed, but the response could not be serialized.\"}";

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
        if (result != null) {
            runLog.add(result);
        }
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

    /**
     * Formats the tool result as JSON for Spring AI's GoogleGenAiChatModel,
     * which parses ToolResponse.responseData() via Jackson into FunctionResponse.
     */
    String forModel(ToolResult result) {
        StringBuilder sb = new StringBuilder();
        if (result != null) {
            if (result.text() != null) {
                sb.append(result.text());
            }
            if (result.table() != null) {
                sb.append("\n(The full table is shown to the user automatically. ")
                  .append("Do not repeat every row; summarise briefly.)");
            }
        }
        try {
            if (objectMapper == null) {
                return SERIALIZATION_FALLBACK_JSON;
            }
            return objectMapper.writeValueAsString(Map.of("result", sb.toString()));
        } catch (Exception ex) {
            log.warn("Failed to serialize tool response for {}: {}", tool != null ? tool.name() : "unknown", ex.getMessage());
            return SERIALIZATION_FALLBACK_JSON;
        }
    }
}