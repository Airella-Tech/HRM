package com.airella.hrm.service;

import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConfirmActionRequest;
import com.airella.hrm.entity.AuditLog;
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
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfirmationServiceTest {

    @Mock private PendingActionRepository pendingActionRepository;
    @Mock private ToolRegistry toolRegistry;
    @Mock private ToolExecutor toolExecutor;
    @Mock private AuditService auditService;
    @Mock private ConversationRepository conversationRepository;
    @Mock private ChatMessageRepository chatMessageRepository;

    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");
    private final UUID pendingId = UUID.randomUUID();

    private ConfirmationService service() {
        return new ConfirmationService(pendingActionRepository, toolRegistry, toolExecutor,
                auditService, conversationRepository, chatMessageRepository, new ObjectMapper());
    }

    private PendingAction pending(Instant expiresAt) {
        PendingAction p = new PendingAction();
        p.setId(pendingId);
        p.setUserId(2L);
        p.setUserRole("HR_MANAGER");
        p.setToolName("approve_leave");
        p.setArgumentsJson("{\"leaveId\":11}");
        p.setSummary("Approve leave 11?");
        p.setExpiresAt(expiresAt);
        return p;
    }

    private ConfirmActionRequest request(boolean confirmed) {
        return new ConfirmActionRequest(null, pendingId, confirmed);
    }

    @Test
    void confirmRunsTheToolOnce() {
        when(pendingActionRepository.findByIdAndUserId(pendingId, 2L))
                .thenReturn(Optional.of(pending(Instant.now().plusSeconds(300))));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingAction.Status.PENDING),
                eq(PendingAction.Status.CONFIRMED), any(Instant.class))).thenReturn(1);
        HrmTool tool = mock(HrmTool.class);
        when(toolRegistry.find("approve_leave")).thenReturn(Optional.of(tool));
        when(toolExecutor.run(eq(hr), eq(tool), any())).thenReturn(ToolResult.text("Leave approved."));

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.INFORMATION);
        assertThat(response.text()).isEqualTo("Leave approved.");
        verify(toolExecutor).run(eq(hr), eq(tool), any());
        verify(auditService).record(eq(hr), eq("approve_leave"), any(),
                eq(AuditLog.Outcome.CONFIRMED), any());
    }

    @Test
    void cancelNeverRunsTheTool() {
        when(pendingActionRepository.findByIdAndUserId(pendingId, 2L))
                .thenReturn(Optional.of(pending(Instant.now().plusSeconds(300))));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingAction.Status.PENDING),
                eq(PendingAction.Status.CANCELLED), any(Instant.class))).thenReturn(1);

        ChatMessageResponse response = service().resolve(hr, "HR", request(false));

        assertThat(response.text()).contains("cancelled");
        verify(toolExecutor, never()).run(any(), any(), any());
        verify(auditService).record(eq(hr), eq("approve_leave"), any(),
                eq(AuditLog.Outcome.CANCELLED), any());
    }

    @Test
    void alreadyHandledRequestIsNotRunAgain() {
        when(pendingActionRepository.findByIdAndUserId(pendingId, 2L))
                .thenReturn(Optional.of(pending(Instant.now().plusSeconds(300))));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingAction.Status.PENDING),
                eq(PendingAction.Status.CONFIRMED), any(Instant.class))).thenReturn(0);

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        verify(toolExecutor, never()).run(any(), any(), any());
    }

    @Test
    void expiredRequestIsRefused() {
        when(pendingActionRepository.findByIdAndUserId(pendingId, 2L))
                .thenReturn(Optional.of(pending(Instant.now().minusSeconds(5))));

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        assertThat(response.text()).contains("expired");
        verify(toolExecutor, never()).run(any(), any(), any());
    }

    @Test
    void someoneElsesRequestIsNotFound() {
        UserContext other = new UserContext("jwt", 99L, "other@test.com", "HR_MANAGER");
        when(pendingActionRepository.findByIdAndUserId(pendingId, 99L)).thenReturn(Optional.empty());

        ChatMessageResponse response = service().resolve(other, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        verify(toolExecutor, never()).run(any(), any(), any());
    }
}