package com.airella.hrm.dto;

import java.util.List;

/**
 * General chatbot starter suggestions returned by {@code GET /api/chat/suggestions}.
 */
public record SuggestionResponse(
        List<SuggestionItem> suggestions
) {
    public record SuggestionItem(
            String label,
            String prompt,
            String category
    ) {
    }
}
