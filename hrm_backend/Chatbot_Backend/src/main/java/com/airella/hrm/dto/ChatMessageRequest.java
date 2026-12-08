package com.airella.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload for sending a user message to the chatbot.
 * {@code conversationId} is nullable when starting a new conversation.
 */
public record ChatMessageRequest(
        UUID conversationId,

        @NotBlank(message = "Message must not be blank")
        @Size(max = 4000, message = "Message must not exceed 4000 characters")
        String message
) {
}

