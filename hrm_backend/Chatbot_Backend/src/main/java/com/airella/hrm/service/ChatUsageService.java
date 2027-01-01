
package com.airella.hrm.service;

import com.airella.hrm.config.ChatLimitProperties;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.entity.Conversation;
import com.airella.hrm.exception.ChatLimitException;
import com.airella.hrm.repository.ChatMessageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class ChatUsageService {

    private final ChatLimitProperties properties;
    private final ChatMessageRepository chatMessageRepository;

    public ChatUsageService(
            ChatLimitProperties properties,
            ChatMessageRepository chatMessageRepository
    ) {
        this.properties = properties;
        this.chatMessageRepository = chatMessageRepository;
    }

    // Validate individual question length.
    public void validateMessageLength(String message) {

        if (message == null || message.isBlank()) {
            throw new ChatLimitException(
                    "EMPTY_MESSAGE",
                    "Please enter a message.",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (message.length() > properties.getMaxMessageLength()) {
            throw new ChatLimitException(
                    "MESSAGE_TOO_LONG",
                    "Your message is too long. Please enter "
                            + properties.getMaxMessageLength()
                            + " characters or fewer.",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    // Validate number of user messages in a conversation.
    public void validateConversationLimit(
            UUID conversationId,
            Long userId
    ) {
        long userMessageCount =
                chatMessageRepository
                        .countByConversationIdAndConversationUserIdAndSender(
                                conversationId,
                                userId,
                                ConversationHistoryResponse.MessageSender.USER
                        );

        if (userMessageCount >=
                properties.getMaxMessagesPerConversation()) {

            throw new ChatLimitException(
                    "CONVERSATION_LIMIT_REACHED",
                    "You have reached the maximum of "
                            + properties.getMaxMessagesPerConversation()
                            + " messages in this conversation. "
                            + "Please start a new chat to continue.",
                    HttpStatus.TOO_MANY_REQUESTS
            );
        }
    }

    // Validate conversation inactivity.
    public void validateSessionExpiry(Conversation conversation) {

        Instant lastActivity = conversation.getUpdatedAt();

        if (lastActivity == null) {
            return;
        }

        long inactiveMinutes =
                Duration.between(lastActivity, Instant.now()).toMinutes();

        if (inactiveMinutes >= properties.getSessionTimeoutMinutes()) {
            throw new ChatLimitException(
                    "SESSION_EXPIRED",
                    "Your chat session has expired. "
                            + "Please start a new chat to continue.",
                    HttpStatus.GONE
            );
        }
    }
}
