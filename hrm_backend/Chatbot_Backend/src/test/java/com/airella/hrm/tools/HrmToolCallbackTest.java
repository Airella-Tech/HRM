package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.model.ModelOptionsUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HrmToolCallbackTest {

    @Mock
    private AuditService auditService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final UserContext employee = new UserContext("jwt", 7L, "emp@test.com", "EMPLOYEE");
    private ToolRunLog runLog;

    private static final class StubTool implements HrmTool {
        private final ToolResult result;
        private final RuntimeException toThrow;

        private StubTool(ToolResult result, RuntimeException toThrow) {
            this.result = result;
            this.toThrow = toThrow;
        }

        @Override
        public String name() {
            return "get_leave_balance";
        }

        @Override
        public String description() {
            return "Test leave balance tool";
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
            if (toThrow != null) {
                throw toThrow;
            }
            return result;
        }
    }

    @BeforeEach
    void setUp() {
        runLog = new ToolRunLog();
    }

    private HrmToolCallback callbackFor(HrmTool tool) {
        ToolExecutor executor = new ToolExecutor(new ToolPermissionService(), auditService);
        return new HrmToolCallback(tool, employee, executor, runLog, objectMapper);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseLikeGoogleGenAi(String json) throws Exception {
        Object parsed = ModelOptionsUtils.OBJECT_MAPPER.readValue(json, Object.class);
        assertThat(parsed).isInstanceOf(Map.class);
        return (Map<String, Object>) parsed;
    }

    @Test
    void returnsValidJsonForSuccessfulTextResult() throws Exception {
        HrmTool tool = new StubTool(ToolResult.text("You currently have no pending requests."), null);
        HrmToolCallback callback = callbackFor(tool);

        String responseJson = callback.call("{}");
        Map<String, Object> parsed = parseLikeGoogleGenAi(responseJson);

        assertThat(parsed.get("result")).isEqualTo("You currently have no pending requests.");
        assertThat(runLog.results()).hasSize(1);
    }

    @Test
    void preservesTableSummaryInstructionInsideJsonResponse() throws Exception {
        ToolResult tableResult = ToolResult.table(
                "Here are your leave balances for 2 leave types based on approved leave usage.",
                new ToolResult.TableData(
                        List.of("Leave Type", "Year", "Total Days", "Used Days", "Remaining Days"),
                        List.of(List.of("Annual Leave", "2026", "14", "6", "8"))),
                new ToolResult.Link("Open Leave Page", "/employee/leave"));
        HrmToolCallback callback = callbackFor(new StubTool(tableResult, null));

        String responseJson = callback.call("{}");
        Map<String, Object> parsed = parseLikeGoogleGenAi(responseJson);

        assertThat((String) parsed.get("result"))
                .contains("Here are your leave balances for 2 leave types based on approved leave usage.")
                .contains("The full table is shown to the user automatically.")
                .contains("Do not repeat every row; summarise briefly.");
        assertThat(runLog.lastTable()).isEqualTo(tableResult);
    }

    @Test
    void handlesEmptyOrNullTextAndNullToolResultSafelyAsValidJson() throws Exception {
        HrmToolCallback emptyTextCallback = callbackFor(new StubTool(ToolResult.text(""), null));
        Map<String, Object> emptyParsed = parseLikeGoogleGenAi(emptyTextCallback.call("{}"));
        assertThat(emptyParsed.get("result")).isEqualTo("");

        HrmToolCallback nullTextCallback = callbackFor(new StubTool(ToolResult.text(null), null));
        Map<String, Object> nullTextParsed = parseLikeGoogleGenAi(nullTextCallback.forModel(ToolResult.text(null)));
        assertThat(nullTextParsed.get("result")).isEqualTo("");

        Map<String, Object> nullResultParsed = parseLikeGoogleGenAi(nullTextCallback.forModel(null));
        assertThat(nullResultParsed.get("result")).isEqualTo("");
    }

    @Test
    void returnsValidJsonWhenToolExecutionFails() throws Exception {
        HrmTool failingTool = new StubTool(null, new IllegalStateException("downstream connection refused"));
        HrmToolCallback callback = callbackFor(failingTool);

        String responseJson = callback.call("{}");
        Map<String, Object> parsed = parseLikeGoogleGenAi(responseJson);

        assertThat((String) parsed.get("result"))
                .contains("couldn't complete that right now")
                .doesNotContain("connection refused");
    }

    @Test
    void fallsBackToValidJsonIfSerializationFails() throws Exception {
        ObjectMapper brokenMapper = mock(ObjectMapper.class);
        when(brokenMapper.writeValueAsString(any()))
                .thenThrow(new JsonProcessingException("boom") {});
        ToolExecutor executor = mock(ToolExecutor.class);
        HrmTool tool = new StubTool(ToolResult.text("OK"), null);
        when(executor.run(eq(employee), eq(tool), any())).thenReturn(ToolResult.text("OK"));

        HrmToolCallback callback = new HrmToolCallback(tool, employee, executor, runLog, brokenMapper);
        String responseJson = callback.call("");
        Map<String, Object> parsed = parseLikeGoogleGenAi(responseJson);

        assertThat((String) parsed.get("result"))
                .contains("could not be serialized");
    }
}
