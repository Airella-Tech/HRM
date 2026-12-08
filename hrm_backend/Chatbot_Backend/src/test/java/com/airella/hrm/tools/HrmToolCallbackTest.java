package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HrmToolCallbackTest {

    @Mock
    private ToolExecutor executor;

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");

    private static class FakeTool implements HrmTool {
        @Override public String name() { return "fake_tool"; }
        @Override public String description() { return "fake"; }
        @Override public RiskLevel risk() { return RiskLevel.READ; }
        @Override public Set<String> allowedRoles() { return Set.of("HR_MANAGER"); }
        @Override public ToolResult execute(UserContext user, Map<String, Object> args) {
            return ToolResult.text("unused");
        }
    }

    private HrmToolCallback callback(ToolRunLog log) {
        return new HrmToolCallback(new FakeTool(), hr, executor, log, mapper);
    }

    @Test
    void plainTextResultIsReturnedAsValidJson() throws Exception {
        when(executor.run(any(), any(), any()))
                .thenReturn(ToolResult.text("There are no pending leave requests right now."));
        ToolRunLog log = new ToolRunLog();

        String output = callback(log).call("{}");

        JsonNode json = mapper.readTree(output);   // throws if it is not valid JSON
        assertThat(json.get("result").asText())
                .isEqualTo("There are no pending leave requests right now.");
        assertThat(log.results()).hasSize(1);
    }

    @Test
    void tableResultIsReturnedAsJsonAndRecordedForTheUser() throws Exception {
        ToolResult table = ToolResult.table(
                "There is 1 pending leave request.",
                new ToolResult.TableData(List.of("ID", "Employee"), List.of(List.of("11", "Kasun"))),
                null);
        when(executor.run(any(), any(), any())).thenReturn(table);
        ToolRunLog log = new ToolRunLog();

        String output = callback(log).call("{}");

        JsonNode json = mapper.readTree(output);
        assertThat(json.get("rows").get(0).get(1).asText()).isEqualTo("Kasun");
        assertThat(log.lastTable()).isSameAs(table);
    }

    @Test
    void garbageArgumentsAreIgnoredInsteadOfFailing() throws Exception {
        when(executor.run(any(), any(), any())).thenReturn(ToolResult.text("ok"));

        String output = callback(new ToolRunLog()).call("not json at all");

        assertThat(mapper.readTree(output).get("result").asText()).isEqualTo("ok");
    }
        @Test
    void stopsAfterTooManyToolCallsInOneMessage() throws Exception {
        when(executor.run(any(), any(), any())).thenReturn(ToolResult.text("ok"));
        HrmToolCallback callback = callback(new ToolRunLog());

        for (int i = 0; i < 5; i++) {
            callback.call("{}");
        }
        String sixth = callback.call("{}");

        assertThat(mapper.readTree(sixth).get("result").asText()).contains("Too many tool calls");
        verify(executor, times(5)).run(any(), any(), any());
    }
}