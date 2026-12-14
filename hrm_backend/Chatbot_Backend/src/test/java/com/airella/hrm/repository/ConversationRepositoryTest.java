package com.airella.hrm.repository;

import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.entity.ChatMessage;
import com.airella.hrm.entity.Conversation;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ConversationRepositoryTest {

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesAndRetrievesMessagesInChronologicalOrderAndEnforcesOwnership() {
        Conversation conv = conversationRepository.save(new Conversation(101L, "General HRM question"));

        Instant t1 = Instant.parse("2026-12-03T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-03T10:00:05Z");
        Instant t3 = Instant.parse("2026-12-03T10:00:10Z");

        ChatMessage m1 = new ChatMessage(conv, ConversationHistoryResponse.MessageSender.USER, null, "First prompt");
        m1.setCreatedAt(t1);
        ChatMessage m2 = new ChatMessage(conv, ConversationHistoryResponse.MessageSender.ASSISTANT, ChatResponseType.INFORMATION, "First reply");
        m2.setCreatedAt(t2);
        ChatMessage m3 = new ChatMessage(conv, ConversationHistoryResponse.MessageSender.USER, null, "Follow-up question");
        m3.setCreatedAt(t3);

        conv.addMessage(m1);
        conv.addMessage(m2);
        conv.addMessage(m3);
        chatMessageRepository.saveAll(List.of(m3, m1, m2));
        entityManager.flush();
        entityManager.clear();

        List<ChatMessage> ordered = chatMessageRepository
                .findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(conv.getId(), 101L);
        assertThat(ordered).extracting(ChatMessage::getContent)
                .containsExactly("First prompt", "First reply", "Follow-up question");

        List<ChatMessage> recentContext = chatMessageRepository
                .findByConversationIdAndConversationUserIdOrderByCreatedAtDesc(conv.getId(), 101L, PageRequest.of(0, 2));
        assertThat(recentContext).extracting(ChatMessage::getContent)
                .containsExactly("Follow-up question", "First reply");

        // Another user cannot view, list, or delete user 101's conversation
        assertThat(conversationRepository.findByIdAndUserId(conv.getId(), 202L)).isEmpty();
        assertThat(conversationRepository.findAllByUserIdOrderByUpdatedAtDesc(202L)).isEmpty();
        assertThat(chatMessageRepository.findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(conv.getId(), 202L)).isEmpty();
        assertThat(conversationRepository.deleteByIdAndUserId(conv.getId(), 202L)).isZero();

        // Owner delete cascades to messages
        assertThat(conversationRepository.deleteByIdAndUserId(conv.getId(), 101L)).isEqualTo(1L);
        entityManager.flush();
        entityManager.clear();

        assertThat(conversationRepository.findById(conv.getId())).isEmpty();
        assertThat(chatMessageRepository.findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(conv.getId(), 101L)).isEmpty();
    }
}
