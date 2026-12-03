package com.airella.hrm.tools;

import java.util.List;

public record ToolResult(String text, TableData table, Link link, boolean needsConfirmation) {
    public record TableData(List<String> columns, List<List<String>> rows) {}
    public record Link(String label, String path) {}

    public static ToolResult text(String text) { return new ToolResult(text, null, null, false); }
    public static ToolResult table(String text, TableData table, Link link) {
        return new ToolResult(text, table, link, false);
    }
    /** Nothing has been changed yet; the user must press Yes first. */
    public static ToolResult confirm(String summary) { return new ToolResult(summary, null, null, true); }
}