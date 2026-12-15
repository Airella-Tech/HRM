package com.airella.hrm.tools;

import com.airella.hrm.repository.PendingActionRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HrmToolCallbackTest {

    @Mock
    private ToolExecutor executor;

    @Mock
    private AuditService auditService;

    @Mock
    private PendingActionRepository pendingActionRepository;

    private final ObjectMapper mapper = new ObjectMapper();
    private final UserContext employee = new UserContext("jwt", 7L, "emp@test.com", "EMPLOYEE");
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");
    private ToolRunLog runLog;


    private static class StubTool implements HrmTool {
        private final RiskLevel risk;
        private final Set<String> roles;
        private final ToolResult result;
        private final RuntimeException toThrow;

        StubTool(RiskLevel risk, Set<String> roles, ToolResult result, RuntimeException toThrow) {
            this.risk = risk;
            this.roles = roles;
            this.result = result;
            this.toThrow = toThrow;
        }


        @Override
        public String name() {
            return "fake_tool";
        }

        @Override
        public String description() {
            return "fake";
        }


        @Override
        public RiskLevel risk() {
            return risk;
        }


        @Override
        public Set<String> allowedRoles() {
            return roles;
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

    private HrmToolCallback mockedCallback(HrmTool tool, UserContext user) {
        return new HrmToolCallback(tool, user, user == employee ? "EMPLOYEE" : "HR", executor, runLog, mapper);
    }


    @SuppressWarnings("unchecked")
    private Map<String, Object> parseLikeGoogleGenAi(String json) throws Exception {
        Object parsed = ModelOptionsUtils.OBJECT_MAPPER.readValue(json, Object.class);
        assertThat(parsed).isInstanceOf(Map.class);
        return (Map<String, Object>) parsed;
    }

    @Test
    void plainTextResultIsReturnedAsValidJson() throws Exception {
        HrmTool tool = new StubTool(RiskLevel.READ, Set.of("HR_MANAGER"), ToolResult.text("unused"), null);
        when(executor.run(any(), any(), any(), any()))
                .thenReturn(ToolResult.text("There are no pending leave requests right now."));

        String output = mockedCallback(tool, hr).call("{}");

        JsonNode json = mapper.readTree(output);
        assertThat(json.get("result").asText())
                .isEqualTo("There are no pending leave requests right now.");
        Map<String, Object> parsed = parseLikeGoogleGenAi(output);
        assertThat(parsed.get("result")).isEqualTo("There are no pending leave requests right now.");
        assertThat(runLog.results()).hasSize(1);
    }

    @Test
    void tableResultIsReturnedAsJsonWithSummaryAndRecordedForTheUser() throws Exception {
        ToolResult table = ToolResult.table(
                "There is 1 pending leave request.",
                new ToolResult.TableData(List.of("ID", "Employee"), List.of(List.of("11", "Kasun"))),
                null);
        HrmTool tool = new StubTool(RiskLevel.READ, Set.of("HR_MANAGER"), table, null);
        when(executor.run(any(), any(), any(), any())).thenReturn(table);

        String output = mockedCallback(tool, hr).call("{}");

        JsonNode json = mapper.readTree(output);
        assertThat(json.get("result").asText()).isEqualTo("There is 1 pending leave request.");
        assertThat(json.get("rows").get(0).get(1).asText()).isEqualTo("Kasun");
        assertThat(json.get("note").asText())
                .contains("The full table is shown to the user automatically.")
                .contains("Do not repeat every row; summarise briefly.");
        parseLikeGoogleGenAi(output);
        assertThat(runLog.lastTable()).isSameAs(table);
    }


    @Test
    void actionToolsPrepareConfirmationWithoutExecutingWrite() throws Exception {
        HrmTool actionTool = new StubTool(RiskLevel.ACTION, Set.of("HR_MANAGER"), null, null);
        when(executor.prepareAction(eq(hr), eq("HR"), eq(actionTool), any(), eq(runLog)))
                .thenReturn(ToolResult.confirm("Approve leave #11 for Kasun"));

        String output = mockedCallback(actionTool, hr).call("{\"leaveId\":11}");


        verify(executor).prepareAction(eq(hr), eq("HR"), eq(actionTool), any(), eq(runLog));
        Map<String, Object> parsed = parseLikeGoogleGenAi(output);
        assertThat((String) parsed.get("result"))
                .contains("Approve leave #11 for Kasun")
                .contains("NOTHING has been changed yet");
    }


    @Test
    void garbageArgumentsAreIgnoredInsteadOfFailing() throws Exception {
        HrmTool tool = new StubTool(RiskLevel.READ, Set.of("HR_MANAGER"), ToolResult.text("ok"), null);
        when(executor.run(any(), any(), any(), any())).thenReturn(ToolResult.text("ok"));

        String output = mockedCallback(tool, hr).call("not json at all");


        assertThat(mapper.readTree(output).get("result").asText()).isEqualTo("ok");
    }


    @Test
    void handlesEmptyOrNullTextAndNullToolResultSafelyAsValidJson() throws Exception {
        HrmTool tool = new StubTool(RiskLevel.READ, Set.of("EMPLOYEE"), ToolResult.text(""), null);
        when(executor.run(any(), any(), any(), any())).thenReturn(ToolResult.text(""));
        HrmToolCallback callback = mockedCallback(tool, employee);

        Map<String, Object> emptyParsed = parseLikeGoogleGenAi(callback.call("{}"));
        assertThat(emptyParsed.get("result")).isEqualTo("");

        Map<String, Object> nullTextParsed = parseLikeGoogleGenAi(callback.forModel(ToolResult.text(null)));
        assertThat(nullTextParsed.get("result")).isEqualTo("");


        Map<String, Object> nullResultParsed = parseLikeGoogleGenAi(callback.forModel(null));

        assertThat(nullResultParsed.get("result")).isEqualTo("");
    }


    @Test
    void returnsValidJsonWhenToolExecutionFails() throws Exception {
        ToolExecutor realExecutor = new ToolExecutor(
                new ToolPermissionService(), auditService, pendingActionRepository, mapper);
        HrmTool failingTool = new StubTool(
                RiskLevel.READ, Set.of("EMPLOYEE"), null,
                new IllegalStateException("downstream connection refused"));
        HrmToolCallback callback = new HrmToolCallback(failingTool, employee, "EMPLOYEE", realExecutor, runLog, mapper);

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
                .thenThrow(new JsonProcessingException("boom") {
                });
        HrmTool tool = new StubTool(RiskLevel.READ, Set.of("EMPLOYEE"), ToolResult.text("OK"), null);
        when(executor.run(eq(employee), eq("EMPLOYEE"), eq(tool), any())).thenReturn(ToolResult.text("OK"));

        HrmToolCallback callback = new HrmToolCallback(tool, employee, "EMPLOYEE", executor, runLog, brokenMapper);
        String responseJson = callback.call("");
        Map<String, Object> parsed = parseLikeGoogleGenAi(responseJson);


        assertThat((String) parsed.get("result"))
                .contains("could not be serialized");
    }

    @Test
    void stopsAfterTooManyToolCallsInOneMessage() throws Exception {
        HrmTool tool = new StubTool(RiskLevel.READ, Set.of("HR_MANAGER"), ToolResult.text("ok"), null);
        when(executor.run(any(), any(), any(), any())).thenReturn(ToolResult.text("ok"));
        HrmToolCallback callback = mockedCallback(tool, hr);

        for (int i = 0; i < 5; i++) {
            callback.call("{}");
        }
        String sixth = callback.call("{}");

        assertThat(mapper.readTree(sixth).get("result").asText()).contains("Too many tool calls");
        verify(executor, times(5)).run(any(), any(), any(), any());
    }
}
