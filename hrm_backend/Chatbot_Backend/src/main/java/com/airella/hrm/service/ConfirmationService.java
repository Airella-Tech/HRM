package com.airella.hrm.service;

import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ConfirmActionRequest;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.entity.ChatMessage;
import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.repository.ChatMessageRepository;
import com.airella.hrm.repository.ConversationRepository;
import com.airella.hrm.repository.PendingActionRepository;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.AuditService;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.ToolExecutor;
import com.airella.hrm.tools.ToolRegistry;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Runs (or cancels) an action the user confirmed. Each pending action works once, for its owner only. */
@Service
public class ConfirmationService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final PendingActionRepository pendingActionRepository;
    private final ToolRegistry toolRegistry;
    private final ToolExecutor toolExecutor;
    private final AuditService auditService;
    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ObjectMapper objectMapper;

    public ConfirmationService(PendingActionRepository pendingActionRepository,
                               ToolRegistry toolRegistry,
                               ToolExecutor toolExecutor,
                               AuditService auditService,
                               ConversationRepository conversationRepository,
                               ChatMessageRepository chatMessageRepository,
                               ObjectMapper objectMapper) {
        this.pendingActionRepository = pendingActionRepository;
        this.toolRegistry = toolRegistry;
        this.toolExecutor = toolExecutor;
        this.auditService = auditService;
        this.conversationRepository = conversationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ChatMessageResponse resolve(UserContext user, String activeArea, ConfirmActionRequest request) {
        UUID conversationId = request.conversationId();

        PendingAction pending = pendingActionRepository
                .findByIdAndUserId(request.confirmationId(), user.userId())
                .orElse(null);
        if (pending == null) {
            return error(conversationId, "I couldn't find that request. It may have expired.");
        }

        Instant now = Instant.now();
        if (now.isAfter(pending.getExpiresAt())) {
            pendingActionRepository.transition(
                    pending.getId(), PendingAction.Status.PENDING, PendingAction.Status.EXPIRED, now);
            return error(conversationId, "This request has expired. Please ask me again.");
        }

        boolean confirmed = Boolean.TRUE.equals(request.confirmed());
        PendingAction.Status target = confirmed
                ? PendingAction.Status.CONFIRMED
                : PendingAction.Status.CANCELLED;
        if (pendingActionRepository.transition(
                pending.getId(), PendingAction.Status.PENDING, target, now) == 0) {
            return error(conversationId, "That request was already handled.");
        }

        Map<String, Object> args = parseArgs(pending.getArgumentsJson());
        String toolName = pending.getToolName();

        if (!confirmed) {
            auditService.record(user, toolName, args, AuditLog.Outcome.CANCELLED, null);
            return reply(user, activeArea, conversationId, "Okay, I cancelled that. Nothing was changed.");
        }

        HrmTool tool = toolRegistry.find(toolName).orElse(null);
        if (tool == null) {
            return error(conversationId, "That action is no longer available.");
        }

        auditService.record(user, toolName, args, AuditLog.Outcome.CONFIRMED, pending.getSummary());
        try {
            tool.validateArgs(args);
        } catch (IllegalArgumentException ex) {
            return error(conversationId, "This can't be done: " + ex.getMessage());
        }

        // Permission is checked again, and the call is audited, inside run().
        // Same area-based role as when the tool was offered to the AI (see ChatService.asArea).
        ToolResult result = toolExecutor.run(ChatService.asArea(user, activeArea), tool, args);
        return reply(user, activeArea, conversationId, result.text());
    }

    private ChatMessageResponse reply(UserContext user, String activeArea, UUID conversationId, String text) {
        if (conversationId != null && activeArea != null) {
            conversationRepository
                    .findByIdAndUserIdAndUserRole(conversationId, user.userId(), activeArea)
                    .ifPresent(conversation -> {
                        chatMessageRepository.save(new ChatMessage(
                                conversation,
                                ConversationHistoryResponse.MessageSender.ASSISTANT,
                                ChatResponseType.INFORMATION,
                                text));
                        conversation.touch();
                        conversationRepository.save(conversation);
                    });
        }
        return new ChatMessageResponse(conversationId, ChatResponseType.INFORMATION, text, null, null);
    }

    private ChatMessageResponse error(UUID conversationId, String text) {
        return new ChatMessageResponse(conversationId, ChatResponseType.ERROR, text, null, null);
    }

    private Map<String, Object> parseArgs(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }
}