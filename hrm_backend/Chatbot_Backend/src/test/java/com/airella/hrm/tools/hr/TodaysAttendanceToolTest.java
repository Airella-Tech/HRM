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
class TodaysAttendanceToolTest {

    @Mock
    private HrmApiClient api;

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");

    @Test
    void countsStatusesAndListsPeopleWhoNeedAttention() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/employees", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[
                  {"id":1,"fullName":"Kasun Perera","departmentName":"SE","status":"ACTIVE"},
                  {"id":2,"fullName":"Nimali Silva","departmentName":"SE","status":"ACTIVE"},
                  {"id":3,"fullName":"Amal Fernando","departmentName":"QA","status":"ACTIVE"},
                  {"id":4,"fullName":"Old Staff","departmentName":"QA","status":"INACTIVE"}
                ]}"""));
        when(api.get(Service.EMPLOYEE, "/api/hr/attendance/daily", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[
                  {"employeeId":1,"status":"PRESENT","clockInTime":"08:55:00"},
                  {"employeeId":2,"status":"LATE","clockInTime":"09:20:00"}
                ]}"""));

        ToolResult result = new TodaysAttendanceTool(api).execute(hr, Map.of());

        assertThat(result.text()).isEqualTo(
                "Today: 1 present, 1 late, 0 half day, 0 absent, 1 not clocked in yet (3 active employees).");
        assertThat(result.table().columns()).containsExactly("Employee", "Department", "Status", "Clock in");
        assertThat(result.table().rows()).containsExactly(
                java.util.List.of("Nimali Silva", "SE", "Late", "09:20:00"),
                java.util.List.of("Amal Fernando", "QA", "Not clocked in", "-"));
    }

    @Test
    void everyoneOnTimeGivesSummaryWithoutTable() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/employees", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[{"id":1,"fullName":"Kasun Perera","departmentName":"SE","status":"ACTIVE"}]}"""));
        when(api.get(Service.EMPLOYEE, "/api/hr/attendance/daily", hr)).thenReturn(mapper.readTree("""
                {"success":true,"data":[{"employeeId":1,"status":"PRESENT","clockInTime":"08:55:00"}]}"""));

        ToolResult result = new TodaysAttendanceTool(api).execute(hr, Map.of());

        assertThat(result.table()).isNull();
        assertThat(result.text()).startsWith("Today: 1 present, 0 late");
    }

    @Test
    void noActiveEmployeesGivesPlainMessage() throws Exception {
        when(api.get(Service.EMPLOYEE, "/api/hr/employees", hr))
                .thenReturn(mapper.readTree("{\"success\":true,\"data\":[]}"));
        when(api.get(Service.EMPLOYEE, "/api/hr/attendance/daily", hr))
                .thenReturn(mapper.readTree("{\"success\":true,\"data\":[]}"));

        ToolResult result = new TodaysAttendanceTool(api).execute(hr, Map.of());

        assertThat(result.text()).contains("no active employees");
    }
}