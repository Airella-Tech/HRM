package com.airella.hrm.tools;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Per-request record of tool results. Created fresh for every chat message. */
public class ToolRunLog {

    private final List<ToolResult> results = new ArrayList<>();
    private UUID pendingId;
    private String pendingSummary;

    public void add(ToolResult result) {
        results.add(result);
    }

    public List<ToolResult> results() {
        return List.copyOf(results);
    }

    /** The last result that has a table, or null. */
    public ToolResult lastTable() {
        for (int i = results.size() - 1; i >= 0; i--) {
            if (results.get(i).table() != null) {
                return results.get(i);
            }
        }
        return null;
    }

    /** The last result that requires user confirmation, or null. */
    public ToolResult lastConfirmation() {
        for (int i = results.size() - 1; i >= 0; i--) {
            if (results.get(i).needsConfirmation()
                    && results.get(i).pendingActionId() != null) {
                return results.get(i);
            }
        }
        return null;
    }


    public void setPending(UUID id, String summary) {
        this.pendingId = id;
        this.pendingSummary = summary;
    }

    public boolean hasPending() {
        return pendingId != null;
    }

    public UUID pendingId() {
        return pendingId;
    }

    public String pendingSummary() {
        return pendingSummary;
    }
        private int calls;

    /** Counts tool calls in this message; used to stop runaway tool loops. */
    public int nextCall() {
        return ++calls;
    }
}