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
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.HrmToolCallback;
import com.airella.hrm.tools.ToolExecutor;
import com.airella.hrm.tools.ToolRegistry;
import com.airella.hrm.tools.ToolResult;
import com.airella.hrm.tools.ToolRunLog;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.airella.hrm.security.InputSanitizer;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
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
    private final ToolRegistry toolRegistry;
    private final ToolExecutor toolExecutor;

    public ChatService(
            ConversationRepository conversationRepository,
            ChatMessageRepository chatMessageRepository,
            ChatClientConfig chatClientConfig,
            ObjectProvider<ChatClient> chatClientProvider,
            ObjectMapper objectMapper,
            ToolRegistry toolRegistry,
            ToolExecutor toolExecutor
    ) {
        this.conversationRepository = conversationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.chatClientConfig = chatClientConfig;
        this.chatClientProvider = chatClientProvider;
        this.objectMapper = objectMapper;
        this.toolRegistry = toolRegistry;
        this.toolExecutor = toolExecutor;
    }

    @Transactional
    public ChatMessageResponse sendMessage(
            UserContext user,
            String activeArea,
            ChatMessageRequest request
    ) {
        Long userId = requireUserId(user);
        String userRole = requireActiveArea(activeArea);
                String promptText = InputSanitizer.clean(request.message());
        if (promptText.isEmpty()) {
            throw new IllegalArgumentException("Message must not be empty.");
        }

        boolean isNewConversation = request.conversationId() == null;
        Conversation conversation = isNewConversation
                ? new Conversation(userId, userRole, deriveTitle(promptText))
                : getOwnedConversation(request.conversationId(), userId, userRole);
        List<Message> contextMessages = isNewConversation
                ? List.of()
                : loadContextMessages(conversation.getId(), userId);

        ToolRunLog runLog = new ToolRunLog();
        String aiReply = callGemini(
                user,
                userRole,
                contextMessages,
                promptText,
                runLog
        );

        // A real pending action must take priority over ordinary AI text or tables.
        ToolResult confirmationResult = runLog.lastConfirmation();
        ToolResult tableResult = confirmationResult == null
                ? runLog.lastTable()
                : null;
        // Tools are chosen by the area the user is working in (Employee / HR / Admin), not only by the JWT role.
        String aiReply = callGemini(asArea(user, userRole), contextMessages, promptText, runLog);

        ChatResponseType responseType = confirmationResult != null
                ? ChatResponseType.CONFIRMATION
                : tableResult != null
                ? ChatResponseType.TABLE
                : ChatResponseType.INFORMATION;

        String replyText = confirmationResult != null
                ? confirmationResult.text()
                : tableResult != null
                ? tableResult.text()
                : aiReply;

        UUID pendingActionId = confirmationResult != null
                ? confirmationResult.pendingActionId()
                : null;
        // What the user sees: a confirmation card, a real table from a tool, or the AI's text.
        ChatResponseType responseType = ChatResponseType.INFORMATION;
        String replyText = aiReply;
        ToolResult tableResult = runLog.lastTable();
        UUID confirmationId = null;
        if (runLog.hasPending()) {
            responseType = ChatResponseType.CONFIRMATION;
            replyText = runLog.pendingSummary();
            confirmationId = runLog.pendingId();
            tableResult = null;
        } else if (tableResult != null) {
            responseType = ChatResponseType.TABLE;
            replyText = tableResult.text();
        }

        if (isNewConversation) {
            conversation = conversationRepository.save(conversation);
        } else {
            conversation.touch();
            conversationRepository.save(conversation);
        }

        // Old confirmation cards must not come back as live buttons when history is reloaded.
        ChatResponseType storedType = responseType == ChatResponseType.CONFIRMATION
                ? ChatResponseType.INFORMATION
                : responseType;
        String storedText = responseType == ChatResponseType.CONFIRMATION
                ? replyText + " (waiting for your confirmation)"
                : replyText;

        ChatMessage userMessage = new ChatMessage(
                conversation,
                ConversationHistoryResponse.MessageSender.USER,
                null,
                promptText
        );
        ChatMessage assistantMessage = new ChatMessage(
                conversation,
                ConversationHistoryResponse.MessageSender.ASSISTANT,
                storedType,
                storedText
        );
        if (tableResult != null) {
            assistantMessage.setTableJson(serializeTable(tableResult.table()));
            if (tableResult.link() != null) {
                assistantMessage.setLinkLabel(tableResult.link().label());
                assistantMessage.setLinkPath(tableResult.link().path());
            }
        }

        if (pendingActionId != null) {
            assistantMessage.setPendingActionId(pendingActionId);
        }
        chatMessageRepository.saveAll(List.of(userMessage, assistantMessage));

        return new ChatMessageResponse(
                conversation.getId(),
                responseType,
                replyText,
                tableResult != null ? tableResult.table() : null,
                tableResult != null ? tableResult.link() : null,
                confirmationId
                tableResult != null ? tableResult.link() : null,
                confirmationResult != null,
                pendingActionId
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
    public void deleteConversation(UserContext user, String activeArea, UUID conversationId) {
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

    private String callGemini(UserContext user,
                              String activeArea,
                              List<Message> contextMessages,
                              String promptText,
                              ToolRunLog runLog) {
        ChatClient chatClient = chatClientProvider.getIfAvailable();
        if (!chatClientConfig.isGeminiConfigured() || chatClient == null) {
            throw new GeminiConfigurationException(
                    "Gemini API is not configured. Please set GEMINI_API_KEY in the backend environment."
            );
        }

        try {
            ChatClient.ChatClientRequestSpec spec = chatClient.prompt()
                    .system(chatClientConfig.getSystemPrompt() + todayLine())
                    .messages(contextMessages)
                    .user(promptText);

            // The AI only ever sees the tools this user's role may use.
            List<ToolCallback> callbacks =
                    buildToolCallbacks(user, activeArea, runLog);
            if (!callbacks.isEmpty()) {
                spec = spec.toolCallbacks(callbacks);
            }

            String reply = spec.call().content();

            if (reply == null || reply.isBlank()) {
                throw new GeminiServiceException("Gemini returned an empty response.", null);
            }
            return reply.trim();
        } catch (GeminiServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Gemini invocation failed: {}", ex.getMessage());
            throw new GeminiServiceException("Failed to obtain response from Gemini.", ex);
        }
    }

    private List<ToolCallback> buildToolCallbacks(
            UserContext user,
            String activeArea,
            ToolRunLog runLog
    ) {
        List<HrmTool> allowed = toolRegistry.toolsFor(user, activeArea);

    /** The AI must know today's date to turn "next Monday" into a real date. */
    private static String todayLine() {
        LocalDate today = LocalDate.now();
        return "\n\nToday's date is " + today + " ("
                + today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ").";
    }

    /**
     * The same user, with the role of the area they are working in. The area was already
     * verified against the JWT by ActiveAreaAuthorizationService, so this never grants more
     * than the user has. The real JWT is still what is sent to the HRM services.
     */
    static UserContext asArea(UserContext user, String area) {
        if (user == null || area == null) {
            return user;
        }
        String role = switch (area) {
            case "EMPLOYEE" -> "EMPLOYEE";
            case "HR" -> "HR_MANAGER";
            case "ADMIN" -> "ADMIN";
            default -> user.role();
        };
        return new UserContext(user.jwt(), user.userId(), user.email(), role);
    }

    private List<ToolCallback> buildToolCallbacks(UserContext user, ToolRunLog runLog) {
        List<HrmTool> allowed = toolRegistry.toolsFor(user);
        List<ToolCallback> callbacks = new ArrayList<>(allowed.size());

        for (HrmTool tool : allowed) {
            callbacks.add(
                    new HrmToolCallback(
                            tool,
                            user,
                            activeArea,
                            toolExecutor,
                            runLog,
                            objectMapper
                    )
            );
        }

        return callbacks;
    }

    private String serializeTable(ToolResult.TableData table) {
        if (table == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(table);
        } catch (JsonProcessingException ex) {
            log.warn("Could not serialize table for storage", ex);
            return null;
        }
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
}