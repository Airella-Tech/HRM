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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FindEmployeeToolTest {

    @Mock
    private HrmApiClient api;

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");

    private void employees() throws Exception {
        lenient().when(api.get(Service.EMPLOYEE, "/api/hr/employees", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[
                  {"employeeId":"EMP-0009","fullName":"Nethmini Karunarathna","departmentName":"SE",
                   "designation":"Intern","status":"ACTIVE","email":"secret@test.com"},
                  {"employeeId":"EMP-0010","fullName":"Kasun Perera","departmentName":"QA",
                   "designation":"Engineer","status":"ACTIVE"},
                  {"employeeId":"EMP-0011","fullName":"Nimali Silva","departmentName":"SE",
                   "designation":"Lead","status":"INACTIVE"}
                ]}"""));
    }

    @Test
    void findsByNamePartCaseInsensitive() throws Exception {
        employees();

        ToolResult result = new FindEmployeeTool(api).execute(hr, Map.of("query", "NETH"));

        assertThat(result.text()).isEqualTo("I found 1 employee matching \"NETH\".");
        assertThat(result.table().columns())
                .containsExactly("Employee ID", "Name", "Department", "Designation", "Status");
        assertThat(result.table().rows()).containsExactly(
                List.of("EMP-0009", "Nethmini Karunarathna", "SE", "Intern", "ACTIVE"));
    }

    @Test
    void findsByDepartmentAndNeverReturnsEmail() throws Exception {
        employees();

        ToolResult result = new FindEmployeeTool(api).execute(hr, Map.of("query", "se"));

        assertThat(result.table().rows()).hasSize(2);
        assertThat(result.table().rows().toString()).doesNotContain("secret@test.com");
    }

    @Test
    void noMatchGivesPlainMessage() throws Exception {
        employees();

        ToolResult result = new FindEmployeeTool(api).execute(hr, Map.of("query", "zzz"));

        assertThat(result.table()).isNull();
        assertThat(result.text()).contains("couldn't find");
    }

    @Test
    void tooShortQueryAsksForMoreAndSkipsTheBackendCall() {
        ToolResult result = new FindEmployeeTool(api).execute(hr, Map.of("query", "a"));

        assertThat(result.text()).contains("name, employee ID or department");
        verify(api, never()).get(Service.EMPLOYEE, "/api/hr/employees", hr);
    }
}