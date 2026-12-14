package com.airella.hrm.controller;

import com.airella.hrm.dto.ChatMessageRequest;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.dto.ConversationSummaryResponse;
import com.airella.hrm.dto.SuggestionResponse;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.service.ActiveAreaAuthorizationService;
import com.airella.hrm.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.airella.hrm.security.InputGuard;

import java.util.List;
import java.util.UUID;
import com.airella.hrm.dto.ConfirmActionRequest;
import com.airella.hrm.service.ConfirmationService;

/**
 * Common REST API endpoints for the HRM AI Chatbot.
 * Identity and ownership are always derived from the authenticated {@link UserContext}.
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

          private final ChatService chatService;
    private final ActiveAreaAuthorizationService activeAreaAuthorizationService;
    private final ConfirmationService confirmationService;
    private final InputGuard inputGuard;

    public ChatController(ChatService chatService,
                          ActiveAreaAuthorizationService activeAreaAuthorizationService,
                          ConfirmationService confirmationService,
                          InputGuard inputGuard) {
        this.chatService = chatService;
        this.activeAreaAuthorizationService = activeAreaAuthorizationService;
        this.confirmationService = confirmationService;
        this.inputGuard = inputGuard;
    }

       @PostMapping("/message")
    public ResponseEntity<ChatMessageResponse> sendMessage(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @Valid @RequestBody ChatMessageRequest request
    ) {
        String verifiedArea = activeAreaAuthorizationService.authorize(activeArea, user);

        // Rate limit + prompt-injection screen. A blocked message never reaches Gemini.
        ChatMessageResponse blocked = inputGuard.screen(user, request);
        if (blocked != null) {
            return ResponseEntity.ok(blocked);
        }

        return ResponseEntity.ok(chatService.sendMessage(user, verifiedArea, request));
    }
        @PostMapping("/confirm")
    public ResponseEntity<ChatMessageResponse> confirmAction(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @Valid @RequestBody ConfirmActionRequest request
    ) {
        String verifiedArea = activeAreaAuthorizationService.authorize(activeArea, user);
        return ResponseEntity.ok(confirmationService.resolve(user, verifiedArea, request));
    }

    @GetMapping("/history")
    public ResponseEntity<List<ConversationSummaryResponse>> listConversations(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea
    ) {

            String verifiedArea =
                    activeAreaAuthorizationService.authorize(activeArea, user);

            return ResponseEntity.ok(
                    chatService.getConversations(user, verifiedArea)
            );
    }

    @GetMapping("/history/{id}")
    public ResponseEntity<ConversationHistoryResponse> getConversationHistory(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @PathVariable UUID id
    ) {
            String verifiedArea =
                    activeAreaAuthorizationService.authorize(activeArea, user);

            return ResponseEntity.ok(
                    chatService.getConversationHistory(user, verifiedArea, id)
            );
    }

    @DeleteMapping("/history/{id}")
    public ResponseEntity<Void> deleteConversation(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @PathVariable UUID id
    ) {
            String verifiedArea =
                    activeAreaAuthorizationService.authorize(activeArea, user);

            chatService.deleteConversation(user, verifiedArea, id);

            return ResponseEntity.noContent().build();
    }

    @GetMapping("/suggestions")
    public ResponseEntity<SuggestionResponse> getSuggestions(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea
    ) {
            activeAreaAuthorizationService.authorize(activeArea, user);

            return ResponseEntity.ok(chatService.getSuggestions(user));
    }
}
