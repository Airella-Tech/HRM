package com.airella.hrm.dto;

import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

/**
 * Unified response payload returned by {@code POST /api/chat/message}.
 * Reuses {@link ToolResult.TableData} and {@link ToolResult.Link} directly from Member 2's tool contract.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatMessageResponse(
        UUID conversationId,
        ChatResponseType type,
        String text,
        ToolResult.TableData table,
        ToolResult.Link link,
        boolean needsConfirmation,
        UUID pendingActionId
) {
    public ChatMessageResponse(
            UUID conversationId,
            ChatResponseType type,
            String text,
            ToolResult.TableData table,
            ToolResult.Link link
    ) {
        this(conversationId, type, text, table, link, false, null);
    }
}
