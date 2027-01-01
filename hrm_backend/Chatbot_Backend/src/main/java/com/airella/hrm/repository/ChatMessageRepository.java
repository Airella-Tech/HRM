package com.airella.hrm.repository;

import com.airella.hrm.entity.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.airella.hrm.dto.ConversationHistoryResponse;

import java.util.List;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    List<ChatMessage> findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(
            UUID conversationId,
            Long userId
    );

    /**
     * Retrieves the most recent messages for an owned conversation in descending order
     * so the chat service can supply bounded context to follow-up prompts.
     */
    List<ChatMessage> findByConversationIdAndConversationUserIdOrderByCreatedAtDesc(
            UUID conversationId,
            Long userId,
            Pageable pageable
    );

    long countByConversationIdAndConversationUserIdAndSender(
            UUID conversationId,
            Long userId,
            ConversationHistoryResponse.MessageSender sender
    );
}
