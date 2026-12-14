package com.airella.hrm.tools;

import java.util.List;
import java.util.UUID;

public record ToolResult(
        String text,
        TableData table,
        Link link,
        boolean needsConfirmation,
        UUID pendingActionId
) {
    public ToolResult(
            String text,
            TableData table,
            Link link,
            boolean needsConfirmation
    ) {
        this(text, table, link, needsConfirmation, null);
    }

    public record TableData(List<String> columns, List<List<String>> rows) {}
    public record Link(String label, String path) {}

    public static ToolResult text(String text) { return new ToolResult(text, null, null, false); }
    public static ToolResult confirm(String summary, UUID pendingActionId) {
        return new ToolResult(summary, null, null, true, pendingActionId);
    }
    public static ToolResult table(String text, TableData table, Link link) {
        return new ToolResult(text, table, link, false);
    }
    /** Nothing has been changed yet; the user must press Yes first. */
    public static ToolResult confirm(String summary) { return new ToolResult(summary, null, null, true); }
}