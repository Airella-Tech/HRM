package com.airella.hrm.service;

import com.airella.hrm.config.ChatClientConfig;
import com.airella.hrm.dto.ChatMessageRequest;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.dto.ConversationSummaryResponse;
import com.airella.hrm.entity.ChatMessage;
import com.airella.hrm.entity.Conversation;
import com.airella.hrm.exception.ConversationAccessDeniedException;
import com.airella.hrm.exception.ConversationNotFoundException;
import com.airella.hrm.exception.GeminiConfigurationException;
import com.airella.hrm.exception.GeminiServiceException;
import com.airella.hrm.repository.ChatMessageRepository;
import com.airella.hrm.repository.ConversationRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Pageable;
import com.airella.hrm.tools.ToolExecutor;
import com.airella.hrm.tools.ToolRegistry;
import com.airella.hrm.rag.retrieval.DocumentRetrievalService;
import com.airella.hrm.rag.retrieval.RetrievedChunk;
import com.airella.hrm.dto.RagSourceReference;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    private static final String AREA = "EMPLOYEE";

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private ChatClientConfig chatClientConfig;

    @Mock
    private ObjectProvider<ChatClient> chatClientProvider;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;

    private ChatService chatService;
    private UserContext employeeUser;

    @Mock
    private ToolRegistry toolRegistry;

    @Mock
    private ToolExecutor toolExecutor;

    @Mock
    private DocumentRetrievalService documentRetrievalService;

    @Mock
    private ChatUsageService chatUsageService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(
                conversationRepository,
                chatMessageRepository,
                chatClientConfig,
                chatClientProvider,
                new ObjectMapper(),
                toolRegistry,
                toolExecutor,
                documentRetrievalService,
                chatUsageService
        );
        employeeUser = new UserContext("jwt-token", 7L, "emp@test.com", "EMPLOYEE");
    }

    /** Stubs the Gemini fluent chain exactly as ChatService.callGemini builds it. */
    private void stubGeminiChain() {
        when(chatClientConfig.isGeminiConfigured()).thenReturn(true);
        when(chatClientProvider.getIfAvailable()).thenReturn(chatClient);
        when(chatClientConfig.getSystemPrompt()).thenReturn("You are the HRM Assistant.");
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.messages(anyList())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
    }

    @Test
    void sendMessageCreatesConversationCallsGeminiAndSavesMessages() {
        stubGeminiChain();
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("Leave requests are submitted through the HRM Leave portal.");

        UUID newConvId = UUID.randomUUID();
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation saved = inv.getArgument(0);
            saved.setId(newConvId);
            return saved;
        });

        ChatMessageResponse response = chatService.sendMessage(
                employeeUser,
                AREA,
                new ChatMessageRequest(null, "How do leave requests work?")
        );

        assertThat(response.conversationId()).isEqualTo(newConvId);
        assertThat(response.type()).isEqualTo(ChatResponseType.INFORMATION);
        assertThat(response.text()).isEqualTo("Leave requests are submitted through the HRM Leave portal.");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> savedMsgsCaptor = ArgumentCaptor.forClass(List.class);
        verify(chatMessageRepository).saveAll(savedMsgsCaptor.capture());
        List<ChatMessage> savedMsgs = savedMsgsCaptor.getValue();
        assertThat(savedMsgs).hasSize(2);
        assertThat(savedMsgs.get(0).getSender()).isEqualTo(ConversationHistoryResponse.MessageSender.USER);
        assertThat(savedMsgs.get(1).getSender()).isEqualTo(ConversationHistoryResponse.MessageSender.ASSISTANT);
    }


    @Test
    void sendMessageRetrievesDocumentContextAndPersistsSources() {
        stubGeminiChain();

        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn(
                "Employees can submit leave requests through the HRM portal. [Source 1]"
        );

        UUID documentId = UUID.randomUUID();
        UUID chunkId = UUID.randomUUID();

        RetrievedChunk chunk = new RetrievedChunk(
                chunkId,
                documentId,
                "Employee Leave Policy",
                "leave-policy.pdf",
                3,
                "Leave Application Process",
                "Employees must submit leave requests through the HRM portal.",
                0.92
        );

        when(documentRetrievalService.retrieve(
                eq(employeeUser),
                eq(AREA),
                eq("How do I submit a leave request?")
        )).thenReturn(List.of(chunk));

        UUID newConvId = UUID.randomUUID();

        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation saved = inv.getArgument(0);
            saved.setId(newConvId);
            return saved;
        });

        ChatMessageResponse response = chatService.sendMessage(
                employeeUser,
                AREA,
                new ChatMessageRequest(null, "How do I submit a leave request?")
        );

        // Verify document retrieval was performed.
        verify(documentRetrievalService).retrieve(
                employeeUser,
                AREA,
                "How do I submit a leave request?"
        );

        // Verify retrieved document content was passed to Gemini.
        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(promptCaptor.capture());

        assertThat(promptCaptor.getValue())
                .contains("Employee Leave Policy")
                .contains("leave-policy.pdf")
                .contains("Employees must submit leave requests")
                .contains("[Source 1]");

        // Verify source reference was returned.
        assertThat(response.sources()).hasSize(1);

        RagSourceReference source = response.sources().get(0);

        assertThat(source.documentId()).isEqualTo(documentId);
        assertThat(source.documentTitle()).isEqualTo("Employee Leave Policy");
        assertThat(source.fileName()).isEqualTo("leave-policy.pdf");
        assertThat(source.pageNumber()).isEqualTo(3);
        assertThat(source.heading()).isEqualTo("Leave Application Process");
        assertThat(source.similarity()).isEqualTo(0.92);

        // Verify source reference was persisted with the assistant message.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> savedMsgsCaptor =
                ArgumentCaptor.forClass(List.class);

        verify(chatMessageRepository).saveAll(savedMsgsCaptor.capture());

        List<ChatMessage> savedMsgs = savedMsgsCaptor.getValue();

        ChatMessage assistantMessage = savedMsgs.stream()
                .filter(message -> message.getSender()
                        == ConversationHistoryResponse.MessageSender.ASSISTANT)
                .findFirst()
                .orElseThrow();

        assertThat(assistantMessage.getSourcesJson())
                .isNotBlank()
                .contains(documentId.toString())
                .contains("Employee Leave Policy")
                .contains("leave-policy.pdf");
    }


    @Test
    void sendMessageReturnsOnlySourcesCitedByGemini() {
        stubGeminiChain();

        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn(
                "According to the policy, employees must follow the approval process. [Source 2]"
        );

        UUID documentId1 = UUID.randomUUID();
        UUID documentId2 = UUID.randomUUID();
        UUID chunkId1 = UUID.randomUUID();
        UUID chunkId2 = UUID.randomUUID();

        RetrievedChunk chunk1 = new RetrievedChunk(
                chunkId1,
                documentId1,
                "Leave Policy",
                "leave-policy.pdf",
                1,
                "Leave Entitlement",
                "Employees are entitled to annual leave.",
                0.95
        );

        RetrievedChunk chunk2 = new RetrievedChunk(
                chunkId2,
                documentId2,
                "Leave Approval Procedure",
                "leave-approval.pdf",
                4,
                "Approval Process",
                "Leave requests must be approved by the manager.",
                0.89
        );

        when(documentRetrievalService.retrieve(
                eq(employeeUser),
                eq(AREA),
                eq("How are leave requests approved?")
        )).thenReturn(List.of(chunk1, chunk2));

        UUID newConvId = UUID.randomUUID();

        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation saved = inv.getArgument(0);
            saved.setId(newConvId);
            return saved;
        });

        ChatMessageResponse response = chatService.sendMessage(
                employeeUser,
                AREA,
                new ChatMessageRequest(null, "How are leave requests approved?")
        );

        // Only Source 2 was cited by Gemini.
        assertThat(response.sources()).hasSize(1);

        RagSourceReference source = response.sources().get(0);

        assertThat(source.documentId()).isEqualTo(documentId2);
        assertThat(source.documentTitle()).isEqualTo("Leave Approval Procedure");
        assertThat(source.fileName()).isEqualTo("leave-approval.pdf");
        assertThat(source.pageNumber()).isEqualTo(4);
        assertThat(source.heading()).isEqualTo("Approval Process");
    }

    @Test
    void sendMessageReturnsNoSourcesWhenGeminiDoesNotCiteAny() {
        stubGeminiChain();

        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn(
                "Employees can submit leave requests through the HRM portal."
        );

        RetrievedChunk chunk = new RetrievedChunk(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Employee Leave Policy",
                "leave-policy.pdf",
                3,
                "Leave Application Process",
                "Employees can submit leave requests through the HRM portal.",
                0.92
        );

        when(documentRetrievalService.retrieve(
                eq(employeeUser),
                eq(AREA),
                eq("How do I submit a leave request?")
        )).thenReturn(List.of(chunk));

        UUID newConvId = UUID.randomUUID();

        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation saved = inv.getArgument(0);
            saved.setId(newConvId);
            return saved;
        });

        ChatMessageResponse response = chatService.sendMessage(
                employeeUser,
                AREA,
                new ChatMessageRequest(null, "How do I submit a leave request?")
        );

        assertThat(response.sources()).isEmpty();
    }

    @Test
    void sendMessageIgnoresInvalidSourceNumbers() {
        stubGeminiChain();

        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn(
                "Employees can submit leave requests through the portal. [Source 99]"
        );

        RetrievedChunk chunk = new RetrievedChunk(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Employee Leave Policy",
                "leave-policy.pdf",
                3,
                "Leave Application Process",
                "Employees can submit leave requests through the HRM portal.",
                0.92
        );

        when(documentRetrievalService.retrieve(
                eq(employeeUser),
                eq(AREA),
                eq("How do I submit a leave request?")
        )).thenReturn(List.of(chunk));

        UUID newConvId = UUID.randomUUID();

        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation saved = inv.getArgument(0);
            saved.setId(newConvId);
            return saved;
        });

        ChatMessageResponse response = chatService.sendMessage(
                employeeUser,
                AREA,
                new ChatMessageRequest(null, "How do I submit a leave request?")
        );

        assertThat(response.sources()).isEmpty();
    }



    @Test
    void sendMessageIncludesPreviousMessagesForFollowUpContext() {
        UUID convId = UUID.randomUUID();
        Conversation existing = new Conversation(7L, AREA, "Leave policy");
        existing.setId(convId);

        ChatMessage prevUser = new ChatMessage(existing, ConversationHistoryResponse.MessageSender.USER, null,
                "What is leave?");
        prevUser.setCreatedAt(Instant.parse("2026-12-03T10:00:00Z"));
        ChatMessage prevAssistant = new ChatMessage(existing,
                ConversationHistoryResponse.MessageSender.ASSISTANT, ChatResponseType.INFORMATION,
                "Paid time off.");
        prevAssistant.setCreatedAt(Instant.parse("2026-12-03T10:00:05Z"));

        when(conversationRepository.findByIdAndUserIdAndUserRole(convId, 7L, AREA)).thenReturn(Optional.of(existing));
        // Descending order as returned by repository
        when(chatMessageRepository.findByConversationIdAndConversationUserIdOrderByCreatedAtDesc(eq(convId), eq(7L), any(Pageable.class)))
                .thenReturn(List.of(prevAssistant, prevUser));

        stubGeminiChain();
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("You can track approval status in your dashboard.");

        ChatMessageResponse response = chatService.sendMessage(
                employeeUser,
                AREA,
                new ChatMessageRequest(convId, "How do I track it?")
        );

        assertThat(response.text()).contains("track approval status");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Message>> contextCaptor = ArgumentCaptor.forClass(List.class);
        verify(requestSpec).messages(contextCaptor.capture());
        List<Message> context = contextCaptor.getValue();
        assertThat(context).hasSize(2);
        assertThat(context.get(0).getText()).isEqualTo("What is leave?");
        assertThat(context.get(1).getText()).isEqualTo("Paid time off.");
    }

    @Test
    void sendMessageRejectsMissingApiKeyAndGeminiErrors() {
        when(chatClientConfig.isGeminiConfigured()).thenReturn(false);

        assertThatThrownBy(() -> chatService.sendMessage(employeeUser, AREA, new ChatMessageRequest(null, "Hello")))
                .isInstanceOf(GeminiConfigurationException.class);

        stubGeminiChain();
        when(requestSpec.call()).thenThrow(new RuntimeException("Upstream 502"));

        assertThatThrownBy(() -> chatService.sendMessage(employeeUser, AREA, new ChatMessageRequest(null, "Hello")))
                .isInstanceOf(GeminiServiceException.class);
    }

    @Test
    void sendMessageRejectsMissingUserIdentity() {
        assertThatThrownBy(() -> chatService.sendMessage(null, AREA, new ChatMessageRequest(null, "Hello")))
                .isInstanceOf(ConversationAccessDeniedException.class);
    }

    @Test
    void sendMessageRejectsMissingOrUnknownActiveArea() {
        ChatMessageRequest request = new ChatMessageRequest(null, "Hello");

        assertThatThrownBy(() -> chatService.sendMessage(employeeUser, null, request))
                .isInstanceOf(ConversationAccessDeniedException.class);
        assertThatThrownBy(() -> chatService.sendMessage(employeeUser, "  ", request))
                .isInstanceOf(ConversationAccessDeniedException.class);
        assertThatThrownBy(() -> chatService.sendMessage(employeeUser, "SUPERADMIN", request))
                .isInstanceOf(ConversationAccessDeniedException.class);
    }


    @Test
    void getConversationHistoryRestoresRagSources() {
        UUID convId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();

        Conversation conversation = new Conversation(7L, AREA, "Leave policy");
        conversation.setId(convId);

        ChatMessage assistantMessage = new ChatMessage(
                conversation,
                ConversationHistoryResponse.MessageSender.ASSISTANT,
                ChatResponseType.INFORMATION,
                "Submit leave requests through the HRM portal. [Source 1]"
        );

        assistantMessage.setId(messageId);
        assistantMessage.setCreatedAt(Instant.parse("2026-12-17T08:00:00Z"));

        assistantMessage.setSourcesJson("""
            [
              {
                "documentId": "%s",
                "documentTitle": "Employee Leave Policy",
                "fileName": "leave-policy.pdf",
                "pageNumber": 3,
                "heading": "Leave Application Process",
                "similarity": 0.92
              }
            ]
            """.formatted(documentId));

        when(conversationRepository.findByIdAndUserIdAndUserRole(
                convId, 7L, AREA
        )).thenReturn(Optional.of(conversation));

        when(chatMessageRepository.findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(
                convId, 7L
        )).thenReturn(List.of(assistantMessage));

        ConversationHistoryResponse response =
                chatService.getConversationHistory(employeeUser, AREA, convId);

        assertThat(response.conversationId()).isEqualTo(convId);
        assertThat(response.messages()).hasSize(1);

        ConversationHistoryResponse.MessageItem message =
                response.messages().get(0);

        assertThat(message.sender())
                .isEqualTo(ConversationHistoryResponse.MessageSender.ASSISTANT);

        assertThat(message.sources()).hasSize(1);

        RagSourceReference source = message.sources().get(0);

        assertThat(source.documentId()).isEqualTo(documentId);
        assertThat(source.documentTitle()).isEqualTo("Employee Leave Policy");
        assertThat(source.fileName()).isEqualTo("leave-policy.pdf");
        assertThat(source.pageNumber()).isEqualTo(3);
        assertThat(source.heading()).isEqualTo("Leave Application Process");
        assertThat(source.similarity()).isEqualTo(0.92);
    }


    @Test
    void historyAndDeleteEnforceOwnershipAndActiveArea() {
        UUID convId = UUID.randomUUID();
        Conversation conv = new Conversation(7L, AREA, "Test conversation");
        conv.setId(convId);
        conv.setCreatedAt(Instant.now());
        conv.setUpdatedAt(Instant.now());

        when(conversationRepository.findAllByUserIdAndUserRoleOrderByUpdatedAtDesc(7L, AREA))
                .thenReturn(List.of(conv));
        List<ConversationSummaryResponse> summaries = chatService.getConversations(employeeUser, AREA);
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).conversationId()).isEqualTo(convId);

        when(conversationRepository.findByIdAndUserIdAndUserRole(convId, 7L, AREA)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> chatService.getConversationHistory(employeeUser, AREA, convId))
                .isInstanceOf(ConversationNotFoundException.class);
        assertThatThrownBy(() -> chatService.deleteConversation(employeeUser, AREA, convId))
                .isInstanceOf(ConversationNotFoundException.class);

        assertThatThrownBy(() -> chatService.getConversations(employeeUser, "INVALID_AREA"))
                .isInstanceOf(ConversationAccessDeniedException.class);
    }
}