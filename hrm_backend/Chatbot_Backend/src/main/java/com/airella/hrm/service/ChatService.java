package com.airella.hrm.service;

import com.airella.hrm.config.ChatClientConfig;
import com.airella.hrm.dto.ChatMessageRequest;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.dto.ConversationSummaryResponse;
import com.airella.hrm.dto.SuggestionResponse;
import com.airella.hrm.entity.ChatMessage;
import com.airella.hrm.entity.Conversation;
import com.airella.hrm.exception.ConversationAccessDeniedException;
import com.airella.hrm.exception.ConversationNotFoundException;
import com.airella.hrm.exception.GeminiConfigurationException;
import com.airella.hrm.exception.GeminiServiceException;
import com.airella.hrm.repository.ChatMessageRepository;
import com.airella.hrm.repository.ConversationRepository;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.airella.hrm.tools.ToolResultCollector;
import com.airella.hrm.tools.recruitment.ListVacanciesTool;
import com.airella.hrm.tools.recruitment.GetApplicationStatsTool;
import com.airella.hrm.tools.recruitment.ListApplicationsTool;
import com.airella.hrm.tools.recruitment.ListMyInterviewsTool;
import com.airella.hrm.tools.recruitment.GetOfferStatusTool;
import java.util.Map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Common chatbot orchestration and conversation history service.
 * Designed as the shared foundation for future Employee, HR, Recruitment, and Admin assistants.
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final int CONTEXT_WINDOW_SIZE = 10;
    private static final int MAX_TITLE_LENGTH = 80;

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatClientConfig chatClientConfig;
    private final ObjectProvider<ChatClient> chatClientProvider;
    private final ObjectMapper objectMapper;
    private final ListVacanciesTool listVacanciesTool;
    private final GetApplicationStatsTool getApplicationStatsTool;
    private final ListApplicationsTool listApplicationsTool;
    private final ListMyInterviewsTool listMyInterviewsTool;
    private final GetOfferStatusTool getOfferStatusTool;

    public ChatService(
            ConversationRepository conversationRepository,
            ChatMessageRepository chatMessageRepository,
            ChatClientConfig chatClientConfig,
            ObjectProvider<ChatClient> chatClientProvider,
            ObjectMapper objectMapper,
            ListVacanciesTool listVacanciesTool,
            GetApplicationStatsTool getApplicationStatsTool,
            ListApplicationsTool listApplicationsTool,
            ListMyInterviewsTool listMyInterviewsTool,
            GetOfferStatusTool getOfferStatusTool
    ) {
        this.conversationRepository = conversationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.chatClientConfig = chatClientConfig;
        this.chatClientProvider = chatClientProvider;
        this.objectMapper = objectMapper;
        this.listVacanciesTool = listVacanciesTool;
        this.getApplicationStatsTool = getApplicationStatsTool;
        this.listApplicationsTool = listApplicationsTool;
        this.listMyInterviewsTool = listMyInterviewsTool;
        this.getOfferStatusTool = getOfferStatusTool;
    }

    @Transactional
    public ChatMessageResponse sendMessage(
            UserContext user,
            String activeArea,
            ChatMessageRequest request
    ) {
        Long userId = requireUserId(user);
        String userRole = requireActiveArea(activeArea);
        String promptText = request.message().trim();

        boolean isNewConversation = request.conversationId() == null;
        Conversation conversation = isNewConversation
                ? new Conversation(userId, userRole, deriveTitle(promptText))
                : getOwnedConversation(request.conversationId(), userId, userRole);
        List<Message> contextMessages = isNewConversation
                ? List.of()
                : loadContextMessages(conversation.getId(), userId);

        GeminiResult geminiResult = callGemini(
                contextMessages,
                promptText,
                user,
                userRole
        );

        String aiReply = geminiResult.text();
        ToolResult toolResult = geminiResult.toolResult();

        if (isNewConversation) {
            conversation = conversationRepository.save(conversation);
        } else {
            conversation.touch();
            conversationRepository.save(conversation);
        }

        ChatMessage userMessage = new ChatMessage(
                conversation,
                ConversationHistoryResponse.MessageSender.USER,
                null,
                promptText
        );
        ChatResponseType responseType = determineResponseType(toolResult);

        ChatMessage assistantMessage = new ChatMessage(
                conversation,
                ConversationHistoryResponse.MessageSender.ASSISTANT,
                responseType,
                aiReply
        );

        if (toolResult != null) {

            if (toolResult.table() != null) {
                try {
                    assistantMessage.setTableJson(
                            objectMapper.writeValueAsString(toolResult.table())
                    );
                } catch (JsonProcessingException ex) {
                    log.warn("Could not serialize chatbot table metadata", ex);
                }
            }

            if (toolResult.link() != null) {
                assistantMessage.setLinkLabel(toolResult.link().label());
                assistantMessage.setLinkPath(toolResult.link().path());
            }
        }
        chatMessageRepository.saveAll(List.of(userMessage, assistantMessage));

        return new ChatMessageResponse(
                conversation.getId(),
                responseType,
                aiReply,
                toolResult == null ? null : toolResult.table(),
                toolResult == null ? null : toolResult.link()
        );
    }

    @Transactional(readOnly = true)
    public List<ConversationSummaryResponse> getConversations(
            UserContext user,
            String activeArea
    ) {
        Long userId = requireUserId(user);
        String userRole = requireActiveArea(activeArea);

        return conversationRepository
                .findAllByUserIdAndUserRoleOrderByUpdatedAtDesc(userId, userRole)
                .stream()
                .map(c -> new ConversationSummaryResponse(
                        c.getId(),
                        c.getTitle(),
                        c.getCreatedAt(),
                        c.getUpdatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationHistoryResponse getConversationHistory(
            UserContext user,
            String activeArea,
            UUID conversationId
    ) {
        Long userId = requireUserId(user);
        String userRole = requireActiveArea(activeArea);
        Conversation conversation = getOwnedConversation(conversationId, userId, userRole);

        List<ConversationHistoryResponse.MessageItem> items = chatMessageRepository
                .findByConversationIdAndConversationUserIdOrderByCreatedAtAsc(conversation.getId(), userId)
                .stream()
                .map(this::toMessageItem)
                .toList();

        return new ConversationHistoryResponse(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt(),
                items
        );
    }

    @Transactional
    public void deleteConversation(UserContext user,  String activeArea,UUID conversationId) {
        Long userId = requireUserId(user);
        String userRole = requireActiveArea(activeArea);
        Conversation conversation = getOwnedConversation(conversationId, userId, userRole);
        conversationRepository.delete(conversation);
    }

    public SuggestionResponse getSuggestions(UserContext user) {
        requireUserId(user);
        List<SuggestionResponse.SuggestionItem> suggestions = List.of(
                new SuggestionResponse.SuggestionItem(
                        "HRM Platform Overview",
                        "What HRM areas can you help me navigate today?",
                        "GENERAL"
                ),
                new SuggestionResponse.SuggestionItem(
                        "Leave Policy Guidance",
                        "How does applying for leave and tracking approvals work in an HRM system?",
                        "LEAVE"
                ),
                new SuggestionResponse.SuggestionItem(
                        "Attendance Process",
                        "How do daily attendance tracking and adjustment requests work?",
                        "ATTENDANCE"
                ),
                new SuggestionResponse.SuggestionItem(
                        "Payroll & Payslips",
                        "What information is typically included in a monthly payslip?",
                        "PAYROLL"
                )
        );
        return new SuggestionResponse(suggestions);
    }

    private Long requireUserId(UserContext user) {
        if (user == null || user.userId() == null) {
            throw new ConversationAccessDeniedException("Authenticated user identity is missing.");
        }
        return user.userId();
    }

    private String requireActiveArea(String activeArea) {

        if (activeArea == null || activeArea.isBlank()) {
            throw new ConversationAccessDeniedException(
                    "Active chatbot area is missing."
            );
        }

        String area = activeArea.trim().toUpperCase();

        if (!List.of("EMPLOYEE", "HR", "RECRUITER", "ADMIN").contains(area)) {
            throw new ConversationAccessDeniedException(
                    "Invalid chatbot area."
            );
        }

        return area;
    }

    private Conversation getOwnedConversation(
            UUID conversationId,
            Long userId,
            String userRole
    ) {
        return conversationRepository
                .findByIdAndUserIdAndUserRole(conversationId, userId, userRole)
                .orElseThrow(() -> new ConversationNotFoundException(conversationId));
    }

    private List<Message> loadContextMessages(UUID conversationId, Long userId) {
        List<ChatMessage> recentDesc = chatMessageRepository
                .findByConversationIdAndConversationUserIdOrderByCreatedAtDesc(
                        conversationId,
                        userId,
                        PageRequest.of(0, CONTEXT_WINDOW_SIZE)
                );
        if (recentDesc.isEmpty()) {
            return List.of();
        }
        List<ChatMessage> chronological = new ArrayList<>(recentDesc);
        Collections.reverse(chronological);

        List<Message> context = new ArrayList<>(chronological.size());
        for (ChatMessage msg : chronological) {
            if (msg.getSender() == ConversationHistoryResponse.MessageSender.USER) {
                context.add(new UserMessage(msg.getContent()));
            } else {
                context.add(new AssistantMessage(msg.getContent()));
            }
        }
        return context;
    }


    private GeminiResult callGemini(
            List<Message> contextMessages,
            String promptText,
            UserContext user,
            String activeArea
    ) {
        ChatClient chatClient = chatClientProvider.getIfAvailable();

        if (!chatClientConfig.isGeminiConfigured() || chatClient == null) {
            throw new GeminiConfigurationException(
                    "Gemini API is not configured. Please set GEMINI_API_KEY in the backend environment."
            );
        }

        final int maxAttempts = 3;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                String reply;
                ToolResult toolResult = null;

                if ("RECRUITER".equals(activeArea)) {

                    ToolResultCollector collector = new ToolResultCollector();

                    reply = chatClient.prompt()
                            .messages(contextMessages)
                            .tools(
                                    listVacanciesTool,
                                    getApplicationStatsTool,
                                    listApplicationsTool,
                                    listMyInterviewsTool,
                                    getOfferStatusTool
                            )
                            .toolContext(Map.of(
                                    "userContext", user,
                                    "toolResultCollector", collector
                            ))
                            .user(promptText)
                            .call()
                            .content();

                    toolResult = collector.get();

                } else {

                    reply = chatClient.prompt()
                            .messages(contextMessages)
                            .user(promptText)
                            .call()
                            .content();
                }

                if (reply == null || reply.isBlank()) {
                    throw new GeminiServiceException(
                            "Gemini returned an empty response.",
                            null
                    );
                }

                return new GeminiResult(reply.trim(), toolResult);

            } catch (GeminiServiceException ex) {
                throw ex;

            } catch (Exception ex) {

                log.error(
                        "Gemini invocation failed (attempt {}/{}): {}",
                        attempt,
                        maxAttempts,
                        ex.getMessage()
                );

                if (!isTemporaryGeminiFailure(ex) || attempt == maxAttempts) {
                    throw new GeminiServiceException(
                            "Gemini is temporarily unavailable. Please try again later.",
                            ex
                    );
                }

                try {
                    long delay = 1000L * attempt;
                    Thread.sleep(delay);

                } catch (InterruptedException interruptedEx) {
                    Thread.currentThread().interrupt();

                    throw new GeminiServiceException(
                            "Gemini request was interrupted.",
                            interruptedEx
                    );
                }
            }
        }

        throw new GeminiServiceException(
                "Failed to obtain response from Gemini.",
                null
        );
    }

    private boolean isTemporaryGeminiFailure(Throwable ex) {

        Throwable current = ex;

        while (current != null) {

            String message = current.getMessage();

            if (message != null) {
                String normalized = message.toLowerCase();

                if (normalized.contains("503")
                        || normalized.contains("429")
                        || normalized.contains("500")
                        || normalized.contains("502")
                        || normalized.contains("504")
                        || normalized.contains("high demand")
                        || normalized.contains("service unavailable")
                        || normalized.contains("resource exhausted")
                        || normalized.contains("rate limit")) {
                    return true;
                }
            }

            current = current.getCause();
        }

        return false;
    }

    private ConversationHistoryResponse.MessageItem toMessageItem(ChatMessage msg) {
        ToolResult.TableData table = deserializeTable(msg.getTableJson());
        ToolResult.Link link = (msg.getLinkLabel() != null && msg.getLinkPath() != null)
                ? new ToolResult.Link(msg.getLinkLabel(), msg.getLinkPath())
                : null;

        return new ConversationHistoryResponse.MessageItem(
                msg.getId(),
                msg.getSender(),
                msg.getResponseType(),
                msg.getContent(),
                table,
                link,
                msg.getCreatedAt()
        );
    }

    private ToolResult.TableData deserializeTable(String tableJson) {
        if (tableJson == null || tableJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(tableJson, ToolResult.TableData.class);
        } catch (JsonProcessingException ex) {
            log.warn("Could not deserialize stored table metadata for message", ex);
            return null;
        }
    }

    private String deriveTitle(String promptText) {
        String normalized = promptText.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= MAX_TITLE_LENGTH) {
            return normalized;
        }
        return normalized.substring(0, MAX_TITLE_LENGTH - 3) + "...";
    }

    private ChatResponseType determineResponseType(ToolResult result) {

        if (result == null) {
            return ChatResponseType.INFORMATION;
        }

        if (result.needsConfirmation()) {
            return ChatResponseType.CONFIRMATION;
        }

        if (result.table() != null) {
            return ChatResponseType.TABLE;
        }

        if (result.link() != null) {
            return ChatResponseType.LINK;
        }

        return ChatResponseType.INFORMATION;
    }

    private record GeminiResult(
            String text,
            ToolResult toolResult
    ) {
    }


}
