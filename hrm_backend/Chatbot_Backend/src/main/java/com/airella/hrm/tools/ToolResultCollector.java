
package com.airella.hrm.tools;

public class ToolResultCollector {

    private volatile ToolResult result;

    /**
     * Stores the latest successful tool result
     * for the current chatbot request.
     */
    public synchronized void set(ToolResult result) {
        if (result != null) {
            this.result = result;
        }
    }

    /**
     * Returns the latest stored tool result.
     */
    public ToolResult get() {
        return result;
    }
}
