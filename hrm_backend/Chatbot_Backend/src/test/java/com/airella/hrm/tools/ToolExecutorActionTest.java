package com.airella.hrm.tools;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.repository.PendingActionRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ToolExecutorActionTest {

    @Mock
    private AuditService auditService;

    @Mock
    private PendingActionRepository pendingActionRepository;

    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");
    private final UserContext employee = new UserContext("jwt", 1L, "emp@test.com", "EMPLOYEE");

    private static class FakeActionTool implements HrmTool {
        boolean executed = false;

        @Override public String name() { return "approve_leave"; }
        @Override public String description() { return "fake"; }
        @Override public RiskLevel risk() { return RiskLevel.ACTION; }
        @Override public Set<String> allowedRoles() { return Set.of("HR_MANAGER"); }
        @Override public void validateArgs(Map<String, Object> args) {
            if (args.get("leaveId") == null) {
                throw new IllegalArgumentException("A valid leave request ID is required.");
            }
        }
        @Override public String confirmationSummary(UserContext user, Map<String, Object> args) {
            return "Approve leave " + args.get("leaveId") + "?";
        }
        @Override public ToolResult execute(UserContext user, Map<String, Object> args) {
            executed = true;
            return ToolResult.text("approved");
        }
    }

    private ToolExecutor executor() {
        return new ToolExecutor(new ToolPermissionService(), auditService,
                pendingActionRepository, new ObjectMapper());
    }

    @Test
    void actionIsSavedAsPendingAndNeverExecuted() {
        when(pendingActionRepository.save(any(PendingAction.class))).thenAnswer(inv -> {
            PendingAction p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        FakeActionTool tool = new FakeActionTool();
        ToolRunLog runLog = new ToolRunLog();

        ToolResult result = executor().prepareAction(hr, tool, Map.of("leaveId", 11), runLog);

        assertThat(result.needsConfirmation()).isTrue();
        assertThat(result.text()).isEqualTo("Approve leave 11?");
        assertThat(tool.executed).isFalse();
        assertThat(runLog.hasPending()).isTrue();
        assertThat(runLog.pendingId()).isNotNull();
        verify(auditService).record(eq(hr), eq("approve_leave"), any(),
                eq(AuditLog.Outcome.CONFIRMATION_REQUESTED), any());
    }

    @Test
    void pendingActionIsSavedWithTheAreaItWasProposedIn() {
        when(pendingActionRepository.save(any(PendingAction.class))).thenAnswer(inv -> {
            PendingAction p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        ToolResult result = executor().prepareAction(
                hr, "hr", new FakeActionTool(), Map.of("leaveId", 11), new ToolRunLog());

        assertThat(result.needsConfirmation()).isTrue();
        ArgumentCaptor<PendingAction> saved = ArgumentCaptor.forClass(PendingAction.class);
        verify(pendingActionRepository).save(saved.capture());
        assertThat(saved.getValue().getActiveArea()).isEqualTo("HR");
        assertThat(saved.getValue().getUserRole()).isEqualTo("HR_MANAGER");
        assertThat(saved.getValue().getActionType()).isEqualTo("TOOL_CONFIRMATION");
        assertThat(saved.getValue().getUserId()).isEqualTo(2L);
    }

    @Test
    void actionsCannotBePreparedInTheRecruitmentAreaOrWithoutAnArea() {
        ToolExecutor executor = executor();

        ToolResult recruiter = executor.prepareAction(
                hr, "RECRUITER", new FakeActionTool(), Map.of("leaveId", 11), new ToolRunLog());
        ToolResult noArea = executor.prepareAction(
                hr, null, new FakeActionTool(), Map.of("leaveId", 11), new ToolRunLog());

        assertThat(recruiter.needsConfirmation()).isFalse();
        assertThat(noArea.needsConfirmation()).isFalse();
        verify(pendingActionRepository, never()).save(any());
    }

    @Test
    void roleWithoutPermissionCannotEvenStartAnAction() {
        FakeActionTool tool = new FakeActionTool();
        ToolRunLog runLog = new ToolRunLog();

        ToolResult result = executor().prepareAction(employee, tool, Map.of("leaveId", 11), runLog);

        assertThat(result.needsConfirmation()).isFalse();
        assertThat(runLog.hasPending()).isFalse();
        verify(pendingActionRepository, never()).save(any());
        verify(auditService).record(eq(employee), eq("approve_leave"), any(),
                eq(AuditLog.Outcome.DENIED), any());
    }

    @Test
    void invalidArgumentsAreRefusedAndNothingIsSaved() {
        FakeActionTool tool = new FakeActionTool();
        ToolRunLog runLog = new ToolRunLog();

        ToolResult result = executor().prepareAction(hr, tool, Map.of(), runLog);

        assertThat(result.needsConfirmation()).isFalse();
        assertThat(result.text()).contains("valid leave request ID");
        verify(pendingActionRepository, never()).save(any());
    }

    @Test
    void secondActionInTheSameRequestIsRefused() {
        when(pendingActionRepository.save(any(PendingAction.class))).thenAnswer(inv -> {
            PendingAction p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        FakeActionTool tool = new FakeActionTool();
        ToolRunLog runLog = new ToolRunLog();
        ToolExecutor executor = executor();

        executor.prepareAction(hr, tool, Map.of("leaveId", 11), runLog);
        ToolResult second = executor.prepareAction(hr, tool, Map.of("leaveId", 12), runLog);

        assertThat(second.needsConfirmation()).isFalse();
        assertThat(second.text()).contains("Only one action");
        verify(pendingActionRepository).save(any(PendingAction.class));   // only the first one
    }
}