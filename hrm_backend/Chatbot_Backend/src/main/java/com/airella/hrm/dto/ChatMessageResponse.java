
package com.airella.hrm.dto;

import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatMessageResponse(
        UUID conversationId,
        ChatResponseType type,
        String text,
        ToolResult.TableData table,
        ToolResult.Link link,
        boolean needsConfirmation,
        UUID pendingActionId,
        List<RagSourceReference> sources
) {
    // Backward-compatible constructor for existing ChatService calls.
    public ChatMessageResponse(
            UUID conversationId,
            ChatResponseType type,
            String text,
            ToolResult.TableData table,
            ToolResult.Link link,
            boolean needsConfirmation,
            UUID pendingActionId
    ) {
        this(
                conversationId,
                type,
                text,
                table,
                link,
                needsConfirmation,
                pendingActionId,
                null
        );
    }

    // Backward-compatible constructor for five-argument calls.
    public ChatMessageResponse(
            UUID conversationId,
            ChatResponseType type,
            String text,
            ToolResult.TableData table,
            ToolResult.Link link
    ) {
        this(
                conversationId,
                type,
                text,
                table,
                link,
                false,
                null,
                null
        );
    }
}
