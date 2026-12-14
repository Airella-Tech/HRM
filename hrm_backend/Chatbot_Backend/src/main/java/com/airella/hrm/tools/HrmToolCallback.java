package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.util.LinkedHashMap;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Exposes one HrmTool to the AI, bound to the current user. Created per
 * request.
 */
public class HrmToolCallback implements ToolCallback {
        private static final int MAX_TOOL_CALLS_PER_MESSAGE = 5;
    private static final int MAX_TOOL_INPUT_LENGTH = 2000;

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final Logger log =
            LoggerFactory.getLogger(HrmToolCallback.class);
    private static final Logger log = LoggerFactory.getLogger(HrmToolCallback.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE=new TypeReference<>(){};
    private static final String SERIALIZATION_FALLBACK_JSON = "{\"result\":\"Tool executed, but the response could not be serialized.\"}";

    private final HrmTool tool;
    private final UserContext user;
    private final String activeArea;
    private final ToolExecutor executor;
    private final ToolRunLog runLog;
    private final ObjectMapper objectMapper;

    public HrmToolCallback(HrmTool tool, UserContext user, ToolExecutor executor,
            ToolRunLog runLog, ObjectMapper objectMapper) {
    public HrmToolCallback(
            HrmTool tool,
            UserContext user,
            String activeArea,
            ToolExecutor executor,
            ToolRunLog runLog,
            ObjectMapper objectMapper
    ) {
        this.tool = tool;
        this.user = user;
        this.activeArea = activeArea;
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
        log.info("AI called tool: {}, activeArea: {}, input: {}",
                tool.name(), activeArea, toolInput);

        if (runLog.nextCall() > MAX_TOOL_CALLS_PER_MESSAGE) {
            return "{\"result\":\"Too many tool calls for one message. "
                    + "Stop and answer the user with what you already have.\"}";
        }
        Map<String, Object> args = parseArgs(toolInput);
        ToolResult result = executor.run(user, activeArea, tool, args);

        log.info("Tool completed: {}, needsConfirmation: {}, pendingActionId: {}",
                tool.name(),
                result.needsConfirmation(),
                result.pendingActionId());

        ToolResult result = tool.risk() == RiskLevel.ACTION
                ? executor.prepareAction(user, tool, args, runLog)
                : executor.run(user, tool, args);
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
                if (toolInput == null || toolInput.isBlank() || toolInput.length() > MAX_TOOL_INPUT_LENGTH) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(toolInput, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    /**
     * What the AI sees. Must be valid JSON for
     * GoogleGenAiChatModel.parseJsonToMap(). The user sees the real table
     * separately.
     */
    String

    forModel(ToolResult result) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (result == null) {
            out.put("result", "");
        } else if (result.needsConfirmation()) {
            out.put("result", "The user has been asked to confirm: " + (result.text() == null ? "" : result.text())
                    + " NOTHING has been changed yet. Tell the user to press Confirm or Cancel. "
                    + "Never say it is done.");
        } else {
            out.put("result", result.text() == null ? "" : result.text());
            if (result.table() != null) {
                out.put("columns", result.table().columns());
                out.put("rows", result.table().rows());
                out.put("note", "The full table is shown to the user automatically. "
                        + "Do not repeat every row; summarise briefly.");
            }
        }
        try {
            if (objectMapper == null) {
                return SERIALIZATION_FALLBACK_JSON;
            }
            return objectMapper.writeValueAsString(out);
        } catch (Exception ex) {
            log.warn("Failed to serialize tool response for {}: {}", tool != null ? tool.name() : "unknown", ex.getMessage());
            return SERIALIZATION_FALLBACK_JSON;
        }
    }
}