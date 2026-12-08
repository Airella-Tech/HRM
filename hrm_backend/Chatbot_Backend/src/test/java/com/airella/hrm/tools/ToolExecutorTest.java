package com.airella.hrm.tools;


import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.security.UserContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;


import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import com.airella.hrm.repository.PendingActionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ToolExecutorTest {

    @Mock
    private AuditService auditService;

    private final UserContext employee = new UserContext("jwt", 1L, "emp@test.com", "EMPLOYEE");
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");

    private static class FakeTool implements HrmTool {
        boolean executed = false;
        RuntimeException toThrow;

        @Override public String name() { return "fake_tool"; }
        @Override public String description() { return "fake"; }
        @Override public RiskLevel risk() { return RiskLevel.READ; }
        @Override public Set<String> allowedRoles() { return Set.of("HR_MANAGER"); }
        @Override public ToolResult execute(UserContext user, Map<String, Object> args) {
            executed = true;
            if (toThrow != null) throw toThrow;
            return ToolResult.text("done");
        }
    }

        @Mock
    private PendingActionRepository pendingActionRepository;

    private ToolExecutor executor() {
        return new ToolExecutor(new ToolPermissionService(), auditService,
                pendingActionRepository, new ObjectMapper());
    }

    @Test
    void employeeCannotRunHrToolAndIsAudited() {
        FakeTool tool = new FakeTool();

        ToolResult result = executor().run(employee, tool, Map.of());

        assertThat(tool.executed).isFalse();
        assertThat(result.text()).contains("permission");
        verify(auditService).record(eq(employee), eq("fake_tool"), any(),
                eq(AuditLog.Outcome.DENIED), any());
    }

    @Test
    void allowedRoleRunsToolAndIsAudited() {
        FakeTool tool = new FakeTool();

        ToolResult result = executor().run(hr, tool, Map.of());

        assertThat(tool.executed).isTrue();
        assertThat(result.text()).isEqualTo("done");
        verify(auditService).record(eq(hr), eq("fake_tool"), any(),
                eq(AuditLog.Outcome.SUCCESS), any());
    }

    @Test
    void downstreamForbiddenBecomesPoliteDenial() {
        FakeTool tool = new FakeTool();
        tool.toThrow = new ToolDeniedException("You are not allowed to access this information.");

        ToolResult result = executor().run(hr, tool, Map.of());

        assertThat(result.text()).contains("not allowed");
        verify(auditService).record(eq(hr), eq("fake_tool"), any(),
                eq(AuditLog.Outcome.DENIED), any());
    }

    @Test
    void unexpectedErrorsAreHiddenFromUser() {
        FakeTool tool = new FakeTool();
        tool.toThrow = new IllegalStateException("jdbc:postgresql://secret-host");

        ToolResult result = executor().run(hr, tool, Map.of());

        assertThat(result.text()).doesNotContain("secret-host");
        verify(auditService).record(eq(hr), eq("fake_tool"), any(),
                eq(AuditLog.Outcome.FAILED), any());
        verify(auditService, never()).record(any(), any(), any(),
                eq(AuditLog.Outcome.SUCCESS), any());
    }
}