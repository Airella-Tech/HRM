package com.airella.hrm.dto;

import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Detailed conversation history returned by {@code GET /api/chat/history/{id}}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConversationHistoryResponse(
        UUID conversationId,
        String title,
        Instant createdAt,
        Instant updatedAt,
        List<MessageItem> messages
) {
    public enum MessageSender {
        USER,
        ASSISTANT
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MessageItem(
            UUID messageId,
            MessageSender sender,
            ChatResponseType type,
            String text,
            ToolResult.TableData table,
            ToolResult.Link link,
            UUID pendingActionId,
            Instant timestamp,
            List<RagSourceReference> sources
    ) {
        // Backward-compatible constructor with pendingActionId.
        public MessageItem(
                UUID messageId,
                MessageSender sender,
                ChatResponseType type,
                String text,
                ToolResult.TableData table,
                ToolResult.Link link,
                UUID pendingActionId,
                Instant timestamp
        ) {
            this(
                    messageId,
                    sender,
                    type,
                    text,
                    table,
                    link,
                    pendingActionId,
                    timestamp,
                    null
            );
        }

        // Backward-compatible constructor without pendingActionId.
        public MessageItem(
                UUID messageId,
                MessageSender sender,
                ChatResponseType type,
                String text,
                ToolResult.TableData table,
                ToolResult.Link link,
                Instant timestamp
        ) {
            this(
                    messageId,
                    sender,
                    type,
                    text,
                    table,
                    link,
                    null,
                    timestamp,
                    null
            );
        }
    }
}