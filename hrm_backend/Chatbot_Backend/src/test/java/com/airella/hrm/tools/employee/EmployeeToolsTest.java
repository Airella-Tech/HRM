package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.Service;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for the Employee Assistant tools. No Spring context, no network: a fake API client is used. */
class EmployeeToolsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final UserContext EMPLOYEE = new UserContext("jwt", 5L, "e@example.com", "EMPLOYEE");

    private static final String BALANCES = """
            {"data":[
              {"leaveTypeId":1,"leaveTypeName":"Annual Leave","year":2026,"totalDays":14,"usedDays":6,"remainingDays":8},
              {"leaveTypeId":2,"leaveTypeName":"Sick Leave","year":2026,"totalDays":7,"usedDays":0,"remainingDays":7}
            ]}""";

    /** Fake Employee Service: answers GETs from a map and records the last POST. */
    static class FakeApi implements HrmApiClient {
        final Map<String, JsonNode> gets = new HashMap<>();
        RuntimeException postError;
        String lastPostPath;
        Object lastPostBody;

        FakeApi respond(String path, String json) {
            try {
                gets.put(path, MAPPER.readTree(json));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return this;
        }

        @Override
        public JsonNode get(Service service, String path, UserContext user) {
            assertEquals(Service.EMPLOYEE, service);
            return gets.get(path);
        }

        @Override
        public JsonNode post(Service service, String path, Object body, UserContext user) {
            lastPostPath = path;
            lastPostBody = body;
            if (postError != null) {
                throw postError;
            }
            return MAPPER.createObjectNode().set("data", MAPPER.createObjectNode().put("id", 77));
        }
                @Override
        public JsonNode patch(Service service, String path, Object body, UserContext user) {
            throw new UnsupportedOperationException("patch is not used by these tests");
        }
                @Override
        public JsonNode put(Service service, String path, Object body, UserContext user) {
            throw new UnsupportedOperationException("put is not used by these tests");
        }
    }

    private static Map<String, Object> leaveArgs() {
        Map<String, Object> args = new HashMap<>();
        args.put("leaveType", "annual");
        args.put("startDate", "2026-12-14");   // Monday
        args.put("endDate", "2026-12-16");     // Wednesday
        args.put("reason", "Family trip");
        return args;
    }

    // ---------------------------------------------------------------- read tools

    @Test
    void leaveBalanceReturnsOneRowPerLeaveType() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, BALANCES);
        ToolResult result = new GetLeaveBalanceTool(api).execute(EMPLOYEE, Map.of());
        assertEquals(2, result.table().rows().size());
        assertEquals("8", result.table().rows().get(0).get(4));
    }

    @Test
    void leaveBalanceExplainsWhenNothingConfigured() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, "{\"data\":[]}");
        ToolResult result = new GetLeaveBalanceTool(api).execute(EMPLOYEE, Map.of());
        assertTrue(result.text().contains("do not have any leave balances"));
    }

    @Test
    void attendanceShowsClockInAndMissingClockOut() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.ATTENDANCE_TODAY,
                "{\"data\":[{\"date\":\"2026-12-09\",\"clockInTime\":\"09:02:11\",\"status\":\"PRESENT\"}]}");
        ToolResult result = new GetTodayAttendanceTool(api).execute(EMPLOYEE, Map.of());
        assertEquals("09:02", result.table().rows().get(0).get(1));
        assertEquals("-", result.table().rows().get(0).get(2));
    }

    @Test
    void attendanceSaysNotClockedInWhenNoRecord() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.ATTENDANCE_TODAY, "{\"data\":[]}");
        ToolResult result = new GetTodayAttendanceTool(api).execute(EMPLOYEE, Map.of());
        assertTrue(result.text().contains("not clocked in"));
    }

    @Test
    void leaveStatusIsNewestFirstAndCanBeFiltered() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.MY_LEAVES, """
                {"data":[
                  {"id":1,"leaveTypeName":"Annual","startDate":"2026-01-01","endDate":"2026-01-02","numberOfDays":2,"status":"APPROVED"},
                  {"id":3,"leaveTypeName":"Sick","startDate":"2026-03-01","endDate":"2026-03-01","numberOfDays":1,"status":"PENDING"}
                ]}""");
        GetLeaveStatusTool tool = new GetLeaveStatusTool(api);

        ToolResult all = tool.execute(EMPLOYEE, Map.of());
        assertEquals("3", all.table().rows().get(0).get(0));

        ToolResult approved = tool.execute(EMPLOYEE, Map.of("status", "approved"));
        assertEquals(1, approved.table().rows().size());
        assertEquals("APPROVED", approved.table().rows().get(0).get(5));
    }

    @Test
    void payslipShowsOnlyHeadlineAmounts() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LATEST_PAYSLIP,
                "{\"data\":[{\"month\":11,\"year\":2026,\"basicSalary\":100000,"
                        + "\"netSalary\":92000,\"bankAccount\":\"123456\"}]}");
        ToolResult result = new GetLatestPayslipTool(api).execute(EMPLOYEE, Map.of());
        assertEquals(2, result.table().rows().size());
        assertTrue(!result.table().rows().toString().contains("123456"));
        assertTrue(result.text().contains("November 2026"));
    }

    // ---------------------------------------------------------------- apply_leave

    @Test
    void applyLeaveIsAnActionSoTheUserMustConfirm() {
        FakeApi api = new FakeApi();
        assertEquals(RiskLevel.ACTION, new ApplyLeaveTool(api).risk());
        assertEquals(RiskLevel.ACTION, new RequestAttendanceAdjustmentTool(api).risk());
    }

    @Test
    void applyLeaveRejectsBadArguments() {
        ApplyLeaveTool tool = new ApplyLeaveTool(new FakeApi());
        String[][] bad = {
                {"endDate", "2026-12-10"},      // before start
                {"startDate", "tomorrow"},      // not a date
                {"reason", ""},                 // missing reason
                {"leaveType", ""},              // missing type
                {"endDate", "2027-06-01"}       // far too long
        };
        for (String[] change : bad) {
            Map<String, Object> args = leaveArgs();
            args.put(change[0], change[1]);
            assertThrows(IllegalArgumentException.class, () -> tool.validateArgs(args), change[0]);
        }
    }

    @Test
    void applyLeaveSummaryShowsTypeDatesAndWorkingDays() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, BALANCES);
        String summary = new ApplyLeaveTool(api).confirmationSummary(EMPLOYEE, leaveArgs());
        assertTrue(summary.contains("Annual Leave"));
        assertTrue(summary.contains("about 3 working day"));
    }

    @Test
    void applyLeaveRefusesWhenBalanceIsTooLow() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, BALANCES);
        Map<String, Object> args = leaveArgs();
        args.put("endDate", "2026-12-31");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new ApplyLeaveTool(api).confirmationSummary(EMPLOYEE, args));
        assertTrue(ex.getMessage().contains("only have 8"));
    }

    @Test
    void applyLeaveListsLeaveTypesWhenTypeIsUnknown() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, BALANCES);
        Map<String, Object> args = leaveArgs();
        args.put("leaveType", "Maternity");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new ApplyLeaveTool(api).confirmationSummary(EMPLOYEE, args));
        assertTrue(ex.getMessage().contains("Annual Leave, Sick Leave"));
    }

    @Test
    void applyLeaveExecuteSendsTheRequestForTheLoggedInUserOnly() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, BALANCES);
        ToolResult result = new ApplyLeaveTool(api).execute(EMPLOYEE, leaveArgs());

        assertEquals(EmployeeApiPaths.APPLY_LEAVE, api.lastPostPath);
        Map<?, ?> body = (Map<?, ?>) api.lastPostBody;
        assertEquals(1L, body.get("leaveTypeId"));
        assertEquals("2026-12-14", body.get("startDate"));
        assertTrue(!body.containsKey("employeeId"), "the employee comes from the JWT, never from the body");
        assertTrue(result.text().contains("submitted"));
    }

    @Test
    void applyLeaveExplainsBackendRejection() {
        FakeApi api = new FakeApi().respond(EmployeeApiPaths.LEAVE_BALANCE, BALANCES);
        api.postError = new RestClientResponseException("Bad Request", 400, "Bad Request", null,
                "{\"message\":\"Leave dates overlap\"}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        ToolResult result = new ApplyLeaveTool(api).execute(EMPLOYEE, leaveArgs());
        assertTrue(result.text().contains("overlap"));
    }

    // ---------------------------------------------------------------- attendance adjustment

    private static String historyPath(LocalDate date) {
        return EmployeeApiPaths.ATTENDANCE_HISTORY + "?startDate=" + date + "&endDate=" + date;
    }

    private static Map<String, Object> adjustmentArgs(LocalDate date) {
        Map<String, Object> args = new HashMap<>();
        args.put("date", date.toString());
        args.put("clockOutTime", "17:30");
        args.put("reason", "Forgot to clock out");
        return args;
    }

    @Test
    void attendanceAdjustmentFlagsTheEmployeesOwnOpenSession() {
        LocalDate day = LocalDate.now().minusDays(1);
        FakeApi api = new FakeApi().respond(historyPath(day),
                "{\"data\":[{\"id\":41,\"clockInTime\":\"08:30:00\",\"clockOutTime\":\"12:00:00\"},"
                        + "{\"id\":42,\"clockInTime\":\"13:00:00\"}]}");
        RequestAttendanceAdjustmentTool tool = new RequestAttendanceAdjustmentTool(api);
        Map<String, Object> args = adjustmentArgs(day);

        tool.validateArgs(args);
        String summary = tool.confirmationSummary(EMPLOYEE, args);
        assertTrue(summary.contains("clock-out 17:30"));
        assertTrue(summary.contains("clock-out not recorded"));

        assertTrue(tool.execute(EMPLOYEE, args).text().contains("sent to HR"));
        assertTrue(api.lastPostPath.startsWith(EmployeeApiPaths.ATTENDANCE_ADJUSTMENT + "?attendanceId=42&reason="));
        assertTrue(api.lastPostPath.contains("clock-out 17.30"));
        assertTrue(api.lastPostBody == null, "the Employee Service takes query parameters, not a body");
    }

    @Test
    void attendanceAdjustmentExplainsWhenThereIsNoRecordOrOneIsAlreadyPending() {
        LocalDate day = LocalDate.now().minusDays(1);
        RequestAttendanceAdjustmentTool none = new RequestAttendanceAdjustmentTool(
                new FakeApi().respond(historyPath(day), "{\"data\":[]}"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> none.confirmationSummary(EMPLOYEE, adjustmentArgs(day)));
        assertTrue(ex.getMessage().contains("no attendance record"));

        RequestAttendanceAdjustmentTool pending = new RequestAttendanceAdjustmentTool(new FakeApi().respond(
                historyPath(day), "{\"data\":[{\"id\":9,\"clockInTime\":\"08:00:00\","
                        + "\"isAdjustmentRequested\":true,\"adjustmentStatus\":\"PENDING\"}]}"));
        ex = assertThrows(IllegalArgumentException.class,
                () -> pending.confirmationSummary(EMPLOYEE, adjustmentArgs(day)));
        assertTrue(ex.getMessage().contains("already waiting"));
    }

    @Test
    void attendanceAdjustmentRejectsFutureDatesBadTimesAndMissingTimes() {
        RequestAttendanceAdjustmentTool tool = new RequestAttendanceAdjustmentTool(new FakeApi());
        String[][] bad = {
                {"date", LocalDate.now().plusDays(1).toString()},
                {"date", "2020-01-01"},
                {"clockOutTime", "25:99"},
                {"reason", ""}
        };
        for (String[] change : bad) {
            Map<String, Object> args = adjustmentArgs(LocalDate.now().minusDays(1));
            args.put(change[0], change[1]);
            assertThrows(IllegalArgumentException.class, () -> tool.validateArgs(args), change[0]);
        }
        Map<String, Object> noTimes = adjustmentArgs(LocalDate.now().minusDays(1));
        noTimes.remove("clockOutTime");
        assertThrows(IllegalArgumentException.class, () -> tool.validateArgs(noTimes));
    }
}
