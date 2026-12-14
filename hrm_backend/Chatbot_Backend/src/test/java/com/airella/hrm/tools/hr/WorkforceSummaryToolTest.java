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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkforceSummaryToolTest {

    @Mock
    private HrmApiClient api;

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");

    @Test
    void groupsActiveEmployeesByDepartmentLargestFirst() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/employees", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[
                  {"fullName":"A","departmentName":"SE","status":"ACTIVE"},
                  {"fullName":"B","departmentName":"SE","status":"ACTIVE"},
                  {"fullName":"C","departmentName":"QA","status":"ACTIVE"},
                  {"fullName":"D","status":"ACTIVE"},
                  {"fullName":"E","departmentName":"QA","status":"TERMINATED"}
                ]}"""));

        ToolResult result = new WorkforceSummaryTool(api).execute(hr, Map.of());

        assertThat(result.text()).isEqualTo("There are 4 active employees across 3 departments.");
        assertThat(result.table().columns()).containsExactly("Department", "Active employees");
        assertThat(result.table().rows()).containsExactly(
                List.of("SE", "2"),
                List.of("No department", "1"),
                List.of("QA", "1"));
    }

    @Test
    void noActiveEmployeesGivesPlainMessage() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/employees", hr))
                .thenReturn(mapper.readTree("{\"success\":true,\"data\":[]}"));

        ToolResult result = new WorkforceSummaryTool(api).execute(hr, Map.of());

        assertThat(result.table()).isNull();
        assertThat(result.text()).contains("no active employees");
    }
}