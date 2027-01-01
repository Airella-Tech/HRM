
package com.airella.hrm.service;

import com.airella.hrm.config.ChatLimitProperties;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.entity.Conversation;
import com.airella.hrm.exception.ChatLimitException;
import com.airella.hrm.repository.ChatMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatUsageServiceTest {

    private ChatMessageRepository chatMessageRepository;
    private ChatUsageService chatUsageService;

    private final UUID conversationId = UUID.randomUUID();
    private final Long userId = 1L;

    @BeforeEach
    void setUp() {
        ChatLimitProperties properties = new ChatLimitProperties();
        properties.setMaxMessageLength(2000);
        properties.setMaxMessagesPerConversation(50);
        properties.setSessionTimeoutMinutes(30);

        chatMessageRepository = mock(ChatMessageRepository.class);

        chatUsageService = new ChatUsageService(
                properties,
                chatMessageRepository
        );
    }

    @Test
    void shouldAllowMessageWhenUserHasSent49Messages() {

        when(chatMessageRepository
                .countByConversationIdAndConversationUserIdAndSender(
                        conversationId,
                        userId,
                        ConversationHistoryResponse.MessageSender.USER
                )).thenReturn(49L);

        assertDoesNotThrow(() ->
                chatUsageService.validateConversationLimit(
                        conversationId,
                        userId
                )
        );
    }

    @Test
    void shouldRejectMessageWhenUserHasSent50Messages() {

        when(chatMessageRepository
                .countByConversationIdAndConversationUserIdAndSender(
                        conversationId,
                        userId,
                        ConversationHistoryResponse.MessageSender.USER
                )).thenReturn(50L);

        assertThrows(
                ChatLimitException.class,
                () -> chatUsageService.validateConversationLimit(
                        conversationId,
                        userId
                )
        );
    }

    @Test
    void shouldAllowSessionWhenInactiveFor29Minutes() {

        Conversation conversation = new Conversation();
        conversation.setUpdatedAt(
                Instant.now().minus(29, ChronoUnit.MINUTES)
        );

        assertDoesNotThrow(() ->
                chatUsageService.validateSessionExpiry(conversation)
        );
    }

    @Test
    void shouldRejectSessionWhenInactiveFor31Minutes() {

        Conversation conversation = new Conversation();
        conversation.setUpdatedAt(
                Instant.now().minus(31, ChronoUnit.MINUTES)
        );

        assertThrows(
                ChatLimitException.class,
                () -> chatUsageService.validateSessionExpiry(conversation)
        );
    }
}
