package com.airella.hrm;

import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.ToolResult;
import com.airella.hrm.tools.employee.GetLeaveBalanceTool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in live verification of Spring AI + Google Gemini (gemini-3.5-flash).
 * Skipped in normal test runs; enabled only when RUN_LIVE_GEMINI_TEST=true.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_GEMINI_TEST", matches = "true")
class GeminiLiveIntegrationTest {

    @DynamicPropertySource
    static void registerLiveKey(DynamicPropertyRegistry registry) {
        String key = System.getenv("LIVE_GEMINI_API_KEY");
        if (key != null && !key.isBlank()) {
            registry.add("spring.ai.google.genai.api-key", () -> key);
        }
    }

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private GetLeaveBalanceTool getLeaveBalanceTool;

    @Test
    void springAiRespondsToGreetingAndFollowsSystemPrompt() {
        String reply = chatClient.prompt()
                .user("Hello! Who are you, and what is my exact annual leave balance right now?")
                .call()
                .content();

        assertThat(reply).isNotBlank();
        // System prompt forbids inventing leave balances when no tools are provided
        assertThat(reply.toLowerCase()).containsAnyOf("hrm", "assistant");
    }

    @Test
    void springAiExecutesToolCallbackAndGeneratesFinalAnswer() {
        AtomicBoolean invoked = new AtomicBoolean(false);
        UserContext employee = new UserContext("test-jwt", 7L, "emp@test.com", "EMPLOYEE");

        var callback = FunctionToolCallback.<Map<String, Object>, String>builder(
                        getLeaveBalanceTool.name(),
                        (args, toolContext) -> {
                            invoked.set(true);
                            ToolResult res = getLeaveBalanceTool.execute(employee, args == null ? Map.of() : args);
                            return res.text();
                        })
                .description(getLeaveBalanceTool.description())
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .inputType(new ParameterizedTypeReference<Map<String, Object>>() {})
                .build();

        String reply = chatClient.prompt()
                .user("Check my leave balance using the available tool and tell me how many annual leave days remain.")
                .toolCallbacks(callback)
                .call()
                .content();

        assertThat(invoked.get()).isTrue();
        assertThat(reply).isNotBlank().contains("8");
    }
}
