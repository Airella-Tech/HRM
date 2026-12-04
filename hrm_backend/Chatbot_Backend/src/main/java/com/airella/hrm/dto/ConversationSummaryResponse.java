package com.airella.hrm.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Summary item returned by {@code GET /api/chat/history}.
 */
public record ConversationSummaryResponse(
        UUID conversationId,
        String title,
        Instant createdAt,
        Instant updatedAt
) {
}
