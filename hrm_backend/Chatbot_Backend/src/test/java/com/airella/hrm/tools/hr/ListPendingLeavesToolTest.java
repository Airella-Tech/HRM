package com.airella.hrm.tools.hr;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ListPendingLeavesToolTest {

    @Mock
    private HrmApiClient api;

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");

    @Test
    void buildsTableFromHrBackendResponse() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/leave/pending", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[
                  {"id":11,"employeeName":"Kasun Perera","leaveTypeName":"Annual",
                   "startDate":"2026-12-10","endDate":"2026-12-12","numberOfDays":3},
                  {"id":12,"employeeName":"Nimali Silva","leaveTypeName":"Sick",
                   "startDate":"2026-12-15","endDate":"2026-12-15","numberOfDays":1}
                ]}"""));

        ToolResult result = new ListPendingLeavesTool(api).execute(hr, Map.of());

        assertThat(result.text()).isEqualTo("There are 2 pending leave requests.");
        assertThat(result.table().columns()).containsExactly(
                "ID", "Employee", "Leave type", "From", "To", "Days");
        assertThat(result.table().rows()).hasSize(2);
        assertThat(result.table().rows().get(0))
                .containsExactly("11", "Kasun Perera", "Annual", "2026-12-10", "2026-12-12", "3");
    }

    @Test
    void emptyListGivesPlainMessage() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/leave/pending", hr))
                .thenReturn(mapper.readTree("{\"success\":true,\"data\":[]}"));

        ToolResult result = new ListPendingLeavesTool(api).execute(hr, Map.of());

        assertThat(result.table()).isNull();
        assertThat(result.text()).contains("no pending");
    }
}