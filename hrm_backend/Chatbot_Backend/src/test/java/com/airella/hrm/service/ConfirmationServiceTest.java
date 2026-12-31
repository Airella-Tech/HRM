package com.airella.hrm.service;

import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConfirmActionRequest;
import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.entity.PendingActionStatus;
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
        p.setActiveArea("HR");
        p.setUserRole("HR_MANAGER");
        p.setActionType("TOOL_CONFIRMATION");
        p.setToolName("approve_leave");
        p.setArgumentsJson("{\"leaveId\":11}");
        p.setSummary("Approve leave 11?");
        p.setExpiresAt(expiresAt);
        return p;
    }

    private void ownedPending(PendingAction p) {
        when(pendingActionRepository.findOwnedActionForUpdate(pendingId, 2L, "HR"))
                .thenReturn(Optional.of(p));
    }

    private ConfirmActionRequest request(boolean confirmed) {
        return new ConfirmActionRequest(null, pendingId, confirmed);
    }

    @Test
    void confirmRunsTheToolOnce() {
        ownedPending(pending(Instant.now().plusSeconds(300)));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingActionStatus.PENDING),
                eq(PendingActionStatus.CONFIRMED), any(Instant.class))).thenReturn(1);
        HrmTool tool = mock(HrmTool.class);
        when(toolRegistry.find("approve_leave")).thenReturn(Optional.of(tool));
        when(toolExecutor.run(eq(hr), eq("HR"), eq(tool), any())).thenReturn(ToolResult.text("Leave approved."));

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.INFORMATION);
        assertThat(response.text()).isEqualTo("Leave approved.");
        verify(toolExecutor).run(eq(hr), eq("HR"), eq(tool), any());
        verify(auditService).record(eq(hr), eq("approve_leave"), any(),
                eq(AuditLog.Outcome.CONFIRMED), any());
    }

    @Test
    void cancelNeverRunsTheTool() {
        ownedPending(pending(Instant.now().plusSeconds(300)));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingActionStatus.PENDING),
                eq(PendingActionStatus.CANCELLED), any(Instant.class))).thenReturn(1);

        ChatMessageResponse response = service().resolve(hr, "HR", request(false));

        assertThat(response.text()).contains("cancelled");
        verify(toolExecutor, never()).run(any(), any(), any(), any());
        verify(auditService).record(eq(hr), eq("approve_leave"), any(),
                eq(AuditLog.Outcome.CANCELLED), any());
    }

    @Test
    void alreadyHandledRequestIsNotRunAgain() {
        ownedPending(pending(Instant.now().plusSeconds(300)));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingActionStatus.PENDING),
                eq(PendingActionStatus.CONFIRMED), any(Instant.class))).thenReturn(0);

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        verify(toolExecutor, never()).run(any(), any(), any(), any());
    }

    @Test
    void expiredRequestIsRefused() {
        ownedPending(pending(Instant.now().minusSeconds(5)));

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        assertThat(response.text()).contains("expired");
        verify(toolExecutor, never()).run(any(), any(), any(), any());
    }

    @Test
    void someoneElsesOrOtherAreaConfirmationIsNotFound() {
        when(pendingActionRepository.findOwnedActionForUpdate(pendingId, 2L, "HR"))
                .thenReturn(Optional.empty());

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        assertThat(response.text()).contains("not found");
        verify(toolExecutor, never()).run(any(), any(), any(), any());
    }

    @Test
    void areaIsUpperCasedBeforeTheOwnerLookup() {
        ownedPending(pending(Instant.now().plusSeconds(300)));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingActionStatus.PENDING),
                eq(PendingActionStatus.CANCELLED), any(Instant.class))).thenReturn(1);

        ChatMessageResponse response = service().resolve(hr, "hr", request(false));

        assertThat(response.text()).contains("cancelled");
        verify(pendingActionRepository).findOwnedActionForUpdate(pendingId, 2L, "HR");
    }

    @Test
    void confirmedActionRunsWithTheRoleOfTheAreaItWasProposedIn() {
        // An HR manager working in the Employee assistant confirms an employee action.
        PendingAction p = pending(Instant.now().plusSeconds(300));
        p.setActiveArea("EMPLOYEE");
        p.setToolName("apply_leave");
        when(pendingActionRepository.findOwnedActionForUpdate(pendingId, 2L, "EMPLOYEE"))
                .thenReturn(Optional.of(p));
        when(pendingActionRepository.transition(eq(pendingId), eq(PendingActionStatus.PENDING),
                eq(PendingActionStatus.CONFIRMED), any(Instant.class))).thenReturn(1);
        HrmTool tool = mock(HrmTool.class);
        when(toolRegistry.find("apply_leave")).thenReturn(Optional.of(tool));
        UserContext asEmployee = new UserContext("jwt", 2L, "hr@test.com", "EMPLOYEE");
        when(toolExecutor.run(eq(asEmployee), eq("EMPLOYEE"), eq(tool), any()))
                .thenReturn(ToolResult.text("Leave request submitted."));

        ChatMessageResponse response = service().resolve(hr, "EMPLOYEE", request(true));

        assertThat(response.text()).isEqualTo("Leave request submitted.");
        verify(toolExecutor).run(eq(asEmployee), eq("EMPLOYEE"), eq(tool), any());
    }

    @Test
    void recruitmentStyleActionIsNotAvailableThroughThisEndpoint() {
        PendingAction recruitment = pending(Instant.now().plusSeconds(300));
        recruitment.setActionType("RECRUITMENT_ACTION");
        ownedPending(recruitment);

        ChatMessageResponse response = service().resolve(hr, "HR", request(true));

        assertThat(response.type()).isEqualTo(ChatResponseType.ERROR);
        verify(toolExecutor, never()).run(any(), any(), any(), any());
    }
}