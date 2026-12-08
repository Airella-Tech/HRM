package com.airella.hrm.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.util.StreamUtils;
import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Configures the shared Spring AI {@link ChatClient} backed by Google Gemini
 * and loads the maintainable general HRM system prompt.
 */
@Configuration
public class ChatClientConfig {

    private static final Logger log = LoggerFactory.getLogger(ChatClientConfig.class);

    private static final String FALLBACK_SYSTEM_PROMPT =
            "You are the Airella HRM AI Assistant. Provide clear, helpful, and concise guidance "
                    + "for general Human Resource Management workflows across Employee, HR, Recruitment, and Admin areas.";

    @Value("${spring.ai.google.genai.api-key:}")
    private String geminiApiKey;

    @Value("${spring.ai.google.genai.chat.options.model:gemini-2.5-flash}")
    private String geminiModel;

    @Value("classpath:prompts/hrm-system-prompt.txt")
    private Resource systemPromptResource;

    private String systemPrompt;

    @PostConstruct
    void init() {
        this.systemPrompt = loadSystemPrompt();
        if (!isGeminiConfigured()) {
            log.warn("GEMINI_API_KEY is not configured. Chatbot service started, but chat requests will return 503 until GEMINI_API_KEY is provided.");
        } else {
            log.info("Gemini ChatClient configuration initialized (model={}).", geminiModel);
        }
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "spring.ai.google.genai",
            name = "api-key"
    )
    public static Client googleGenAiClient(
            @Value("${spring.ai.google.genai.api-key}") String apiKey) {

        HttpRetryOptions retryOptions = HttpRetryOptions.builder()
                .attempts(3)
                .initialDelay(1.0)
                .maxDelay(4.0)
                .expBase(2.0)
                .httpStatusCodes(408, 429, 500, 502, 503, 504, 529)
                .build();

        HttpOptions httpOptions = HttpOptions.builder()
                .retryOptions(retryOptions)
                .build();

        log.info("Creating Google GenAI client with automatic retry enabled.");

        return Client.builder()
                .apiKey(apiKey)
                .httpOptions(httpOptions)
                .build();
    }

    @Bean
    public ChatClient hrmChatClient(
            ObjectProvider<ChatClient.Builder> builderProvider) {

        ChatClient.Builder builder = builderProvider.getIfAvailable();

        if (builder == null) {
            throw new IllegalStateException("ChatClient.Builder is not available.");
        }

        String prompt = systemPrompt;

        if (prompt == null || prompt.isBlank()) {
            log.warn("System prompt is not initialized. Loading it now.");
            prompt = loadSystemPrompt();
        }

        if (prompt == null || prompt.isBlank()) {
            prompt = FALLBACK_SYSTEM_PROMPT;
        }

        return builder
                .defaultSystem(prompt)
                .build();
    }

    public boolean isGeminiConfigured() {
        return geminiApiKey != null && !geminiApiKey.isBlank();
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    private String loadSystemPrompt() {

        if (systemPromptResource == null || !systemPromptResource.exists()) {
            log.warn("System prompt resource not found; using fallback HRM system prompt.");
            return FALLBACK_SYSTEM_PROMPT;
        }

        try {
            String loaded = StreamUtils.copyToString(
                    systemPromptResource.getInputStream(),
                    StandardCharsets.UTF_8
            ).trim();

            if (loaded.isEmpty()) {
                log.warn("System prompt file is empty; using fallback HRM system prompt.");
                return FALLBACK_SYSTEM_PROMPT;
            }

            return loaded;

        } catch (IOException ex) {
            log.warn("Failed to read system prompt resource; using fallback HRM system prompt.", ex);
            return FALLBACK_SYSTEM_PROMPT;
        }
    }

}
