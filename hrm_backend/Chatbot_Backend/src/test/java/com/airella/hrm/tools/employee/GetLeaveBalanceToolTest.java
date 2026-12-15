package com.airella.hrm.tools.employee;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.repository.PendingActionRepository;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.AuditService;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolDeniedException;
import com.airella.hrm.tools.ToolExecutor;
import com.airella.hrm.tools.ToolPermissionService;
import com.airella.hrm.tools.ToolRegistry;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetLeaveBalanceToolTest {

        private static final String LEAVE_BALANCE_PATH = "/api/employee/leave/balance";

        @Mock
        private HrmApiClient api;

        @Mock
        private AuditService auditService;

        @Mock
        private PendingActionRepository pendingActionRepository;

        private final ObjectMapper mapper = new ObjectMapper();
        private final UserContext employee = new UserContext("employee-jwt", 7L, "emp@test.com", "EMPLOYEE");
        private final UserContext hrUser = new UserContext("hr-jwt", 8L, "hr@test.com", "HR_MANAGER");

        private GetLeaveBalanceTool tool;

        @BeforeEach
        void setUp() {
                tool = new GetLeaveBalanceTool(api);
        }

        @Test
        void metadataMatchesEmployeeReadContractAndRegistryDiscovery() {
                assertThat(tool.name()).isEqualTo("get_leave_balance");
                assertThat(tool.risk()).isEqualTo(RiskLevel.READ);
                assertThat(tool.allowedRoles()).containsExactly("EMPLOYEE");
                assertThat(tool.description()).doesNotContainIgnoringCase("mock");

                ToolRegistry registry = new ToolRegistry(List.of(tool));
                assertThat(registry.toolsFor(employee, "EMPLOYEE")).containsExactly(tool);
                assertThat(registry.toolsFor(hrUser, "HR")).isEmpty();
                
        }

        @Test
        void returnsLeaveBalanceTableForMultipleLeaveTypesAndForwardsEmployeeContext() throws Exception {
                when(api.get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, employee)).thenReturn(mapper.readTree("""
                                {
                                  "success": true,
                                  "message": "Operation successful",
                                  "data": [
                                    {
                                      "id": 1,
                                      "employeeId": 7,
                                      "employeeName": "Amal Perera",
                                      "leaveTypeId": 10,
                                      "leaveTypeName": "Annual Leave",
                                      "year": 2026,
                                      "totalDays": 14,
                                      "usedDays": 6,
                                      "remainingDays": 8
                                    },
                                    {
                                      "id": 2,
                                      "employeeId": 7,
                                      "employeeName": "Amal Perera",
                                      "leaveTypeId": 11,
                                      "leaveTypeName": "Sick Leave",
                                      "year": 2026,
                                      "totalDays": 7,
                                      "usedDays": 2,
                                      "remainingDays": 5
                                    },
                                    {
                                      "id": 3,
                                      "employeeId": 7,
                                      "employeeName": "Amal Perera",
                                      "leaveTypeId": 12,
                                      "leaveTypeName": "Casual Leave",
                                      "year": 2026,
                                      "totalDays": 5,
                                      "usedDays": 0,
                                      "remainingDays": 5
                                    }
                                  ]
                                }"""));

                ToolResult result = tool.execute(employee, Map.of());

                verify(api).get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, employee);
                assertThat(result.needsConfirmation()).isFalse();
                assertThat(result.text())
                                .contains("3 leave types")
                                .contains("approved leave usage")
                                .contains("pending leave requests are not deducted");
                assertThat(result.table()).isNotNull();
                assertThat(result.table().columns()).containsExactly(
                                "Leave Type", "Year", "Total Days", "Used Days", "Remaining Days");
                assertThat(result.table().rows()).containsExactly(
                                List.of("Annual Leave", "2026", "14", "6", "8"),
                                List.of("Sick Leave", "2026", "7", "2", "5"),
                                List.of("Casual Leave", "2026", "5", "0", "5"));
                assertThat(result.link()).isNotNull();
                assertThat(result.link().label()).isEqualTo("Open Leave Page");
                assertThat(result.link().path()).isEqualTo("/employee/leave");
        }

        @Test
        void returnsFriendlyMessageWhenLeaveBalanceListIsEmpty() throws Exception {
                when(api.get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, employee))
                                .thenReturn(mapper.readTree(
                                                "{\"success\":true,\"message\":\"Operation successful\",\"data\":[]}"));

                ToolResult result = tool.execute(employee, Map.of());

                verify(api).get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, employee);
                assertThat(result.table()).isNull();
                assertThat(result.link()).isNull();
                assertThat(result.needsConfirmation()).isFalse();
                assertThat(result.text()).contains("do not have any leave balances configured");
        }

        @Test
        void rejectsUnauthorizedRoleWithoutCallingEmployeeBackend() {
                // Role enforcement is central (ToolRegistry + ToolPermissionService via ToolExecutor),
                // not inside the tool, so it is tested through the executor.
                ToolExecutor executor = new ToolExecutor(
                        new ToolPermissionService(), auditService, pendingActionRepository, mapper);

                ToolResult result = executor.run(hrUser, tool, Map.of());

                assertThat(result.text()).isEqualTo("You don't have permission to use 'get_leave_balance'.");
                verify(auditService).record(eq(hrUser), eq("get_leave_balance"), any(),
                        eq(AuditLog.Outcome.DENIED), any());
                verifyNoInteractions(api);
        }

        @Test
        void propagatesApiFailuresSafelyThroughToolExecutorWithoutExposingInternals() {
                when(api.get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, employee))
                                .thenThrow(new IllegalStateException(
                                                "http://localhost:5006 internal stack employee-jwt"));

                assertThatThrownBy(() -> tool.execute(employee, Map.of()))
                                .isInstanceOf(IllegalStateException.class);

                ToolExecutor executor = new ToolExecutor(
                                new ToolPermissionService(), auditService, pendingActionRepository, mapper);
                ToolResult safeResult = executor.run(employee, tool, Map.of());

                assertThat(safeResult.text())
                                .doesNotContain("localhost:5006")
                                .doesNotContain("employee-jwt")
                                .contains("couldn't complete that right now");
                verify(auditService).record(eq(employee), eq("get_leave_balance"), any(),
                                eq(AuditLog.Outcome.FAILED), any());
        }

        @Test
        void propagatesDownstreamForbiddenAsToolDeniedThroughToolExecutor() {
                when(api.get(Service.EMPLOYEE, LEAVE_BALANCE_PATH, employee))
                                .thenThrow(new ToolDeniedException("You are not allowed to access this information."));

                ToolExecutor executor = new ToolExecutor(
                                new ToolPermissionService(), auditService, pendingActionRepository, mapper);
                ToolResult deniedResult = executor.run(employee, tool, Map.of());

                assertThat(deniedResult.text()).isEqualTo("You are not allowed to access this information.");
                verify(auditService).record(eq(employee), eq("get_leave_balance"), any(),
                                eq(AuditLog.Outcome.DENIED), any());
        }
}
