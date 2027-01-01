
package com.airella.hrm.controller;

import com.airella.hrm.dto.ChatMessageRequest;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ConfirmActionRequest;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.dto.ConversationSummaryResponse;
import com.airella.hrm.dto.PendingActionRequest;
import com.airella.hrm.dto.SuggestionResponse;
import com.airella.hrm.security.InputGuard;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.service.ActiveAreaAuthorizationService;
import com.airella.hrm.service.ChatService;
import com.airella.hrm.service.ConfirmationService;
import com.airella.hrm.tools.PendingActionService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.airella.hrm.service.ChatUsageService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final ActiveAreaAuthorizationService activeAreaAuthorizationService;
    private final PendingActionService pendingActionService;
    private final ConfirmationService confirmationService;
    private final InputGuard inputGuard;
    private final ChatUsageService chatUsageService;

    public ChatController(
            ChatService chatService,
            ActiveAreaAuthorizationService activeAreaAuthorizationService,
            PendingActionService pendingActionService,
            ConfirmationService confirmationService,
            InputGuard inputGuard,
            ChatUsageService chatUsageService
    ) {
        this.chatService = chatService;
        this.activeAreaAuthorizationService = activeAreaAuthorizationService;
        this.pendingActionService = pendingActionService;
        this.confirmationService = confirmationService;
        this.inputGuard = inputGuard;
        this.chatUsageService = chatUsageService;
    }

    @PostMapping("/message")
    public ResponseEntity<ChatMessageResponse> sendMessage(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @Valid @RequestBody ChatMessageRequest request
    ) {
        String verifiedArea =
                activeAreaAuthorizationService.authorize(activeArea, user);

// Validate message length before input screening.
        chatUsageService.validateMessageLength(request.message());

        ChatMessageResponse blocked = inputGuard.screen(user, request);
        if (blocked != null) {
            return ResponseEntity.ok(blocked);
        }

        return ResponseEntity.ok(
                chatService.sendMessage(user, verifiedArea, request)
        );
    }

    @PostMapping("/confirm")
    public ResponseEntity<ChatMessageResponse> confirmAction(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @Valid @RequestBody ConfirmActionRequest request
    ) {
        String verifiedArea =
                activeAreaAuthorizationService.authorize(activeArea, user);

        return ResponseEntity.ok(
                confirmationService.resolve(user, verifiedArea, request)
        );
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

    @PostMapping("/actions/confirm")
    public ResponseEntity<Map<String, Object>> confirmPendingAction(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @Valid @RequestBody PendingActionRequest request
    ) {
        String verifiedArea =
                activeAreaAuthorizationService.authorize(activeArea, user);

        if (!"RECRUITER".equalsIgnoreCase(verifiedArea)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of(
                            "success", false,
                            "message", "Pending actions are only available in Recruitment."
                    )
            );
        }

        JsonNode result = pendingActionService.confirmPendingAction(
                request.pendingActionId(),
                user,
                verifiedArea
        );

        if (result == null) {
            return ResponseEntity.status(HttpStatus.GONE).body(
                    Map.of(
                            "success", false,
                            "message", "This confirmation has expired. Please submit the action again."
                    )
            );
        }

        return ResponseEntity.ok(
                Map.of(
                        "success", true,
                        "message", "Action completed successfully.",
                        "result", result
                )
        );
    }

    @PostMapping("/actions/cancel")
    public ResponseEntity<Map<String, Object>> cancelPendingAction(
            @AuthenticationPrincipal UserContext user,
            @RequestHeader("X-Active-Area") String activeArea,
            @Valid @RequestBody PendingActionRequest request
    ) {
        String verifiedArea =
                activeAreaAuthorizationService.authorize(activeArea, user);

        if (!"RECRUITER".equalsIgnoreCase(verifiedArea)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of(
                            "success", false,
                            "message", "Pending actions are only available in Recruitment."
                    )
            );
        }

        boolean cancelled = pendingActionService.cancelPendingAction(
                request.pendingActionId(),
                user,
                verifiedArea
        );

        if (!cancelled) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(
                    Map.of(
                            "success", false,
                            "message", "This action could not be cancelled. It may have expired or already been processed."
                    )
            );
        }

        return ResponseEntity.ok(
                Map.of(
                        "success", true,
                        "message", "Action cancelled successfully."
                )
        );
    }
}
