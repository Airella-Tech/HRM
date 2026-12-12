package com.airella.hrm.tools.employee;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.HrmApiClient;
import com.airella.hrm.tools.HrmTool;
import com.airella.hrm.tools.RiskLevel;
import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Summary of the logged-in employee's latest payslip. Read only.
 * Data minimisation: only the headline amounts are returned, never bank or personal details.
 */
@Component
public class GetLatestPayslipTool implements HrmTool {

    private final HrmApiClient api;

    public GetLatestPayslipTool(HrmApiClient api) {
        this.api = api;
    }

    @Override
    public String name() {
        return "get_latest_payslip";
    }

    @Override
    public String description() {
        return "Returns a summary of the logged-in employee's own latest payslip (pay period, basic salary, "
                + "allowances, deductions, net salary). Use when the user asks to see their latest payslip or salary. "
                + "It cannot show other people's payslips.";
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
                EmployeeToolSupport.get(api, EmployeeApiPaths.LATEST_PAYSLIP, user));
        ToolResult.Link link = new ToolResult.Link("Open Payslips Page", EmployeeApiPaths.PAGE_PAYSLIPS);

        if (EmployeeToolSupport.isEmpty(data)) {
            return new ToolResult("You do not have a payslip available yet.", null, link, false);
        }
        JsonNode slip = data.isArray() ? data.get(0) : data;

        List<List<String>> rows = new ArrayList<>();
        addRow(rows, "Basic salary", slip, "basicSalary", "basicPay");
        addRow(rows, "Allowances", slip, "totalAllowances", "allowances");
        addRow(rows, "Gross salary", slip, "grossSalary", "grossPay");
        addRow(rows, "Deductions", slip, "totalDeductions", "deductions");
        addRow(rows, "Net salary", slip, "netSalary", "netPay");

        if (rows.isEmpty()) {
            return new ToolResult("I found your latest payslip but could not read its amounts. "
                    + "Please open the Payslips page.", null, link, false);
        }

        String period = monthName(EmployeeToolSupport.text(slip, "payPeriod", "period", "month"));
        String year = EmployeeToolSupport.text(slip, "year");
        String label = period.equals("-") ? "your latest payslip"
                : "your payslip for " + period + (year.equals("-") || period.contains(year) ? "" : " " + year);

        return ToolResult.table(
                "Here is a summary of " + label + ".",
                new ToolResult.TableData(List.of("Item", "Amount"), rows),
                link);
    }

    /** PayslipDTO.month is a number (1-12); show it as a month name. Anything else is returned unchanged. */
    private static String monthName(String value) {
        try {
            int month = Integer.parseInt(value.trim());
            if (month >= 1 && month <= 12) {
                return Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
            }
        } catch (NumberFormatException ignored) {
            // not a number
        }
        return value;
    }

    private static void addRow(List<List<String>> rows, String label, JsonNode slip, String... fields) {
        String value = EmployeeToolSupport.text(slip, fields);
        if (!value.equals("-")) {
            rows.add(List.of(label, value));
        }
    }
}
