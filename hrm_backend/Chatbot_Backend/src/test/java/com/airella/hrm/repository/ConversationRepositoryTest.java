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
        void savesAndRetrievesMessagesInChronologicalOrderAndEnforcesOwnershipAndAreaIsolation() {
                Conversation conv = conversationRepository
                                .save(new Conversation(101L, "EMPLOYEE", "General HRM question"));

                Instant t1 = Instant.parse("2026-12-03T10:00:00Z");
                Instant t2 = Instant.parse("2026-12-03T10:00:05Z");
                Instant t3 = Instant.parse("2026-12-03T10:00:10Z");

                ChatMessage m1 = new ChatMessage(conv, ConversationHistoryResponse.MessageSender.USER, null,
                                "First prompt");
                m1.setCreatedAt(t1);
                ChatMessage m2 = new ChatMessage(conv, ConversationHistoryResponse.MessageSender.ASSISTANT,
                                ChatResponseType.INFORMATION, "First reply");
                m2.setCreatedAt(t2);
                ChatMessage m3 = new ChatMessage(conv, ConversationHistoryResponse.MessageSender.USER, null,
                                "Follow-up question");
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
                                .findByConversationIdAndConversationUserIdOrderByCreatedAtDesc(conv.getId(), 101L,
                                                PageRequest.of(0, 2));
                assertThat(recentContext).extracting(ChatMessage::getContent)
                                .containsExactly("Follow-up question", "First reply");

                // Owner can find it in the right area
                assertThat(conversationRepository.findByIdAndUserIdAndUserRole(conv.getId(), 101L, "EMPLOYEE"))
                                .isPresent();
                assertThat(conversationRepository.findAllByUserIdAndUserRoleOrderByUpdatedAtDesc(101L, "EMPLOYEE"))
                                .hasSize(1);

                // Another user cannot view or list user 101's conversation
                assertThat(conversationRepository.findByIdAndUserIdAndUserRole(conv.getId(), 202L, "EMPLOYEE"))
                                .isEmpty();
                assertThat(conversationRepository.findAllByUserIdAndUserRoleOrderByUpdatedAtDesc(202L, "EMPLOYEE"))
                                .isEmpty();
                assertThat(chatMessageRepository
                                .findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(conv.getId(), 202L))
                                .isEmpty();

                // Same user cannot see it through a different chatbot area
                assertThat(conversationRepository.findByIdAndUserIdAndUserRole(conv.getId(), 101L, "HR")).isEmpty();
                assertThat(conversationRepository.findAllByUserIdAndUserRoleOrderByUpdatedAtDesc(101L, "HR")).isEmpty();

                // Owner delete cascades to messages
                Conversation owned = conversationRepository
                                .findByIdAndUserIdAndUserRole(conv.getId(), 101L, "EMPLOYEE")
                                .orElseThrow();
                conversationRepository.delete(owned);
                entityManager.flush();
                entityManager.clear();

                assertThat(conversationRepository.findById(conv.getId())).isEmpty();
                assertThat(chatMessageRepository
                                .findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(conv.getId(), 101L))
                                .isEmpty();
        }
}
