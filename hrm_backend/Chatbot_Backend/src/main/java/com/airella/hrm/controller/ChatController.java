package com.airella.hrm.controller;

import com.airella.hrm.dto.ChatMessageRequest;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.dto.ConversationSummaryResponse;
import com.airella.hrm.dto.SuggestionResponse;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Common REST API endpoints for the HRM AI Chatbot.
 * Identity and ownership are always derived from the authenticated {@link UserContext}.
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/message")
    public ResponseEntity<ChatMessageResponse> sendMessage(
            @AuthenticationPrincipal UserContext user,
            @Valid @RequestBody ChatMessageRequest request
    ) {
        return ResponseEntity.ok(chatService.sendMessage(user, request));
    }

    @GetMapping("/history")
    public ResponseEntity<List<ConversationSummaryResponse>> listConversations(
            @AuthenticationPrincipal UserContext user
    ) {
        return ResponseEntity.ok(chatService.getConversations(user));
    }

    @GetMapping("/history/{id}")
    public ResponseEntity<ConversationHistoryResponse> getConversationHistory(
            @AuthenticationPrincipal UserContext user,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(chatService.getConversationHistory(user, id));
    }

    @DeleteMapping("/history/{id}")
    public ResponseEntity<Void> deleteConversation(
            @AuthenticationPrincipal UserContext user,
            @PathVariable UUID id
    ) {
        chatService.deleteConversation(user, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/suggestions")
    public ResponseEntity<SuggestionResponse> getSuggestions(
            @AuthenticationPrincipal UserContext user
    ) {
        return ResponseEntity.ok(chatService.getSuggestions(user));
    }
}
