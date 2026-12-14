package com.airella.hrm.dto;

import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

/**
 * Unified response payload returned by {@code POST /api/chat/message} and {@code POST /api/chat/confirm}.
 * {@code confirmationId} is only set when {@code type} is CONFIRMATION.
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
        ToolResult.Link link,
        UUID confirmationId
) {
    public ChatMessageResponse(
            UUID conversationId,
            ChatResponseType type,
            String text,
            ToolResult.TableData table,
            ToolResult.Link link
    ) {
        this(conversationId, type, text, table, link, null);
    }
}
