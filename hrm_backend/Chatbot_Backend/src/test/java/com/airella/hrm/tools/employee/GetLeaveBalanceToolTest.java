package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolDeniedException;
import com.airella.hrm.tools.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GetLeaveBalanceToolTest {

    private final GetLeaveBalanceTool tool = new GetLeaveBalanceTool();

    @Test
    void metadataMatchesEmployeeReadContract() {
        assertThat(tool.name()).isEqualTo("get_leave_balance");
        assertThat(tool.risk()).isEqualTo(RiskLevel.READ);
        assertThat(tool.allowedRoles()).containsExactly("EMPLOYEE");
        assertThat(tool.description()).containsIgnoringCase("mock");
    }

    @Test
    void returnsClearlyLabelledMockLeaveBalanceForEmployee() {
        UserContext employee = new UserContext("jwt", 7L, "emp@test.com", "EMPLOYEE");

        ToolResult result = tool.execute(employee, Map.of());

        assertThat(result.needsConfirmation()).isFalse();
        assertThat(result.text()).contains("Mock leave balance data").contains("Annual leave: 8 days remaining");
        assertThat(result.table()).isNotNull();
        assertThat(result.table().rows()).hasSize(3);
        assertThat(result.link()).isNotNull();
        assertThat(result.link().path()).isEqualTo("/employee/leave");
    }

    @Test
    void rejectsUnauthorizedRole() {
        UserContext hrUser = new UserContext("jwt", 8L, "hr@test.com", "HR_MANAGER");

        assertThatThrownBy(() -> tool.execute(hrUser, Map.of()))
                .isInstanceOf(ToolDeniedException.class);
        assertThatThrownBy(() -> tool.execute(null, Map.of()))
                .isInstanceOf(ToolDeniedException.class);
    }
}
