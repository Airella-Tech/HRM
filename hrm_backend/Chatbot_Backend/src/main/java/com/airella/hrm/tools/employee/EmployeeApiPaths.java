package com.airella.hrm.tools.employee;

/**
 * Every Employee Service route and HRM web page used by the Employee Assistant tools.
 * If a route is different in your Employee Service controllers, change it HERE only.
 *
 * "CONFIRM" = taken from the proposal / naming pattern, NOT yet verified against the controllers.
 * Open the Employee Service controllers and check each one before testing (see the guide).
 */
final class EmployeeApiPaths {

    private EmployeeApiPaths() {
    }

    // ---- Employee Service routes ----
    /** Verified: already used by GetLeaveBalanceTool. */
    static final String LEAVE_BALANCE = "/api/employee/leave/balance";
    /** CONFIRM: GET, the logged-in employee's own leave requests. */
    /** Verified: GET /api/employee/leave, the logged-in employee's own leave requests. */
    static final String MY_LEAVES = "/api/employee/leave";
    /** CONFIRM: POST, create a leave request for the logged-in employee. */
    static final String APPLY_LEAVE = "/api/employee/leave/apply";
    /** CONFIRM: GET, today's attendance record of the logged-in employee. */
    static final String ATTENDANCE_TODAY = "/api/employee/attendance/today";
    /** CONFIRM: POST, create an attendance adjustment request. */
    static final String ATTENDANCE_ADJUSTMENT = "/api/employee/attendance/adjustment-request";
    /** GET ?startDate=&endDate= (yyyy-MM-dd): the employee's own attendance records in a range. */
    static final String ATTENDANCE_HISTORY = "/api/employee/attendance/history";
    /** CONFIRM: GET, latest payslip of the logged-in employee. */
    /** Verified: GET /api/employee/payslips, list sorted newest first; the tool reads the first item. */
    static final String LATEST_PAYSLIP = "/api/employee/payslips";

    // ---- HRM web pages (React Router paths) used for the "Open ... page" link button ----
    /** Verified: used by GetLeaveBalanceTool. */
    static final String PAGE_LEAVE = "/employee/leave";
    /** CONFIRM against hrm_frontend routes. */
    static final String PAGE_ATTENDANCE = "/employee/attendance";
    /** CONFIRM against hrm_frontend routes. */
    static final String PAGE_PAYSLIPS = "/employee/payslips";
}
