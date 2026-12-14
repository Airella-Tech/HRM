package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Today's clock-in / clock-out status of the logged-in employee. Read only. */
@Component
public class GetTodayAttendanceTool implements HrmTool {

    private final HrmApiClient api;

    public GetTodayAttendanceTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "get_today_attendance";
    }

    @Override
    public String description() {
        return "Returns the logged-in employee's own attendance for today: clock-in time, clock-out time and status. "
                + "Use when the user asks if they clocked in/out today or what their attendance is today.";
    }

    @Override
    public RiskLevel risk() {
        return RiskLevel.READ;
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("EMPLOYEE");
    }

    @Override
    public ToolResult execute(UserContext user, Map<String, Object> args) {
        JsonNode data = EmployeeToolSupport.data(
                EmployeeToolSupport.get(api, EmployeeApiPaths.ATTENDANCE_TODAY, user));
        ToolResult.Link link = new ToolResult.Link("Open Attendance Page", EmployeeApiPaths.PAGE_ATTENDANCE);

        if (EmployeeToolSupport.isEmpty(data)) {
            return new ToolResult("You have no attendance record for today yet. You have not clocked in.",
                    null, link, false);
        }

        // The Employee Service returns one entry per clock-in / clock-out session.
        List<JsonNode> sessions = new ArrayList<>();
        if (data.isArray()) {
            data.forEach(sessions::add);
        } else {
            sessions.add(data);
        }

        List<List<String>> rows = new ArrayList<>();
        boolean stillClockedIn = false;
        for (JsonNode session : sessions) {
            String clockOut = EmployeeToolSupport.shortTime(
                    EmployeeToolSupport.text(session, "clockOutTime", "checkOutTime", "clockOut", "checkOut"));
            stillClockedIn |= clockOut.equals("-");
            rows.add(List.of(
                    EmployeeToolSupport.text(session, "date", "attendanceDate"),
                    EmployeeToolSupport.shortTime(
                            EmployeeToolSupport.text(session, "clockInTime", "checkInTime", "clockIn", "checkIn")),
                    clockOut,
                    EmployeeToolSupport.text(session, "status", "attendanceStatus")));
        }

        String summary = stillClockedIn
                ? "You are currently clocked in. Here is your attendance for today."
                : "Here is your attendance for today.";
        return ToolResult.table(summary,
                new ToolResult.TableData(List.of("Date", "Clock In", "Clock Out", "Status"), rows),
                link);
    }
}
