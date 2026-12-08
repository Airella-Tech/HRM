package com.airella.hrm.dto;

import com.airella.hrm.tools.ToolResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ChatDtoTest {

    private Validator validator;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Test
    void chatMessageRequestAllowsNullConversationIdAndRejectsBlankMessage() {
        ChatMessageRequest validNew = new ChatMessageRequest(null, "What is an HRM platform?");
        assertThat(validator.validate(validNew)).isEmpty();

        ChatMessageRequest blank = new ChatMessageRequest(UUID.randomUUID(), "   ");
        Set<ConstraintViolation<ChatMessageRequest>> violations = validator.validate(blank);
        assertThat(violations).hasSize(1);
    }

    @Test
    void chatMessageResponseReusesToolResultTypesAndOmitsNulls() throws Exception {
        UUID conversationId = UUID.randomUUID();
        ToolResult.TableData table = new ToolResult.TableData(
                List.of("Column A", "Column B"),
                List.of(List.of("Value 1", "Value 2"))
        );
        ToolResult.Link link = new ToolResult.Link("Open Portal", "/dashboard");

        ChatMessageResponse response = new ChatMessageResponse(
                conversationId,
                ChatResponseType.TABLE,
                "Summary text",
                table,
                link
        );

        String json = objectMapper.writeValueAsString(response);
        assertThat(json).contains("\"type\":\"TABLE\"");
        assertThat(json).contains("\"columns\":[\"Column A\",\"Column B\"]");
        assertThat(json).contains("\"path\":\"/dashboard\"");
    }

    @Test
    void historySummaryAndSuggestionDtosSerializeCleanly() throws Exception {
        UUID conversationId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-03T16:45:00Z");

        ConversationSummaryResponse summary = new ConversationSummaryResponse(
                conversationId,
                "Leave policy question",
                now,
                now
        );
        ConversationHistoryResponse history = new ConversationHistoryResponse(
                conversationId,
                "Leave policy question",
                now,
                now,
                List.of(new ConversationHistoryResponse.MessageItem(
                        UUID.randomUUID(),
                        ConversationHistoryResponse.MessageSender.USER,
                        null,
                        "How does leave approval work?",
                        null,
                        null,
                        now
                ))
        );
        SuggestionResponse suggestions = new SuggestionResponse(List.of(
                new SuggestionResponse.SuggestionItem("HRM Overview", "What can you help with?", "GENERAL")
        ));

        assertThat(objectMapper.writeValueAsString(summary)).contains("\"title\":\"Leave policy question\"");
        assertThat(objectMapper.writeValueAsString(history)).contains("\"sender\":\"USER\"");
        assertThat(objectMapper.writeValueAsString(suggestions)).contains("\"category\":\"GENERAL\"");
    }
}
