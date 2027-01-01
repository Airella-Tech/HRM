package com.airella.hrm.controller;

import com.airella.hrm.service.ConfirmationService;
import com.airella.hrm.config.SecurityConfig;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConversationHistoryResponse;
import com.airella.hrm.dto.ConversationSummaryResponse;
import com.airella.hrm.dto.SuggestionResponse;
import com.airella.hrm.exception.ActiveAreaVerificationException;
import com.airella.hrm.exception.ConversationAccessDeniedException;
import com.airella.hrm.exception.ConversationNotFoundException;
import com.airella.hrm.exception.GeminiConfigurationException;
import com.airella.hrm.exception.GeminiServiceException;
import com.airella.hrm.exception.GlobalExceptionHandler;
import com.airella.hrm.security.JwtAuthenticationFilter;
import com.airella.hrm.security.JwtService;
import com.airella.hrm.service.ActiveAreaAuthorizationService;
import com.airella.hrm.service.ChatService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.airella.hrm.security.InputGuard;
import com.airella.hrm.tools.PendingActionService;
import com.airella.hrm.service.ChatUsageService;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@WebMvcTest(ChatController.class)
@Import({ SecurityConfig.class, JwtService.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class })
class ChatControllerTest {

        private static final String AREA_HEADER = "X-Active-Area";
        private static final String AREA = "employee";
        private static final String AREA_ROLE = "EMPLOYEE";

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private ChatService chatService;

        @MockitoBean
        private ChatUsageService chatUsageService;

        @MockitoBean
        private ActiveAreaAuthorizationService activeAreaAuthorizationService;

            @MockitoBean
    private ConfirmationService confirmationService;
    
        @MockitoBean
    private InputGuard inputGuard;

            @MockitoBean
        private PendingActionService pendingActionService;

        @Value("${jwt.secret}")
        private String jwtSecret;

        @BeforeEach
        void allowEmployeeArea() {
                when(activeAreaAuthorizationService.authorize(eq(AREA), any())).thenReturn(AREA_ROLE);
        }

        private String bearerToken() {
                String token = Jwts.builder()
                                .setSubject("employee@test.com")
                                .claim("userId", 42L)
                                .claim("role", "EMPLOYEE")
                                .setIssuedAt(new Date())
                                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes()), SignatureAlgorithm.HS256)
                                .compact();
                return "Bearer " + token;
        }

        @Test
        void unauthenticatedRequestsReturn401() throws Exception {
                mockMvc.perform(post("/api/chat/message")
                                .header(AREA_HEADER, AREA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"Hello\"}"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void sendMessageValidAndValidationError() throws Exception {
                UUID convId = UUID.randomUUID();
                when(chatService.sendMessage(any(), eq(AREA_ROLE), any())).thenReturn(
                                new ChatMessageResponse(convId, ChatResponseType.INFORMATION, "Hello! How can I help?",
                                                null, null));

                mockMvc.perform(post("/api/chat/message")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"Hello\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversationId").value(convId.toString()))
                                .andExpect(jsonPath("$.type").value("INFORMATION"))
                                .andExpect(jsonPath("$.text").value("Hello! How can I help?"));

                mockMvc.perform(post("/api/chat/message")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"   \"}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.fieldErrors.message").exists());
        }

        @Test
        void historyAndSuggestionsEndpointsWork() throws Exception {
                UUID convId = UUID.randomUUID();
                Instant now = Instant.parse("2026-12-03T16:45:00Z");

                when(chatService.getConversations(any(), eq(AREA_ROLE))).thenReturn(List.of(
                                new ConversationSummaryResponse(convId, "General chat", now, now)));
                when(chatService.getConversationHistory(any(), eq(AREA_ROLE), eq(convId))).thenReturn(
                                new ConversationHistoryResponse(convId, "General chat", now, now, List.of()));
                doNothing().when(chatService).deleteConversation(any(), eq(AREA_ROLE), eq(convId));
                when(chatService.getSuggestions(any())).thenReturn(
                                new SuggestionResponse(List.of(
                                                new SuggestionResponse.SuggestionItem("HRM Overview",
                                                                "What can you help with?", "GENERAL"))));

                mockMvc.perform(get("/api/chat/history")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].conversationId").value(convId.toString()));

                mockMvc.perform(get("/api/chat/history/{id}", convId)
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversationId").value(convId.toString()));

                mockMvc.perform(delete("/api/chat/history/{id}", convId)
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isNoContent());

                mockMvc.perform(get("/api/chat/suggestions")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.suggestions[0].label").value("HRM Overview"));
        }

        @Test
        void globalExceptionHandlerMapsAllErrorCasesSafely() throws Exception {
                UUID convId = UUID.randomUUID();
                when(activeAreaAuthorizationService.authorize(eq("employee"), any())).thenReturn("EMPLOYEE");

                doThrow(new ConversationNotFoundException(convId))
                                .when(chatService).getConversationHistory(any(), eq(AREA_ROLE), eq(convId));
                mockMvc.perform(get("/api/chat/history/{id}", convId)
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.status").value(404));

                doThrow(new ConversationAccessDeniedException("Forbidden"))
                                .when(chatService).getConversationHistory(any(), eq(AREA_ROLE), eq(convId));
                mockMvc.perform(get("/api/chat/history/{id}", convId)
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.status").value(403));

                doThrow(new GeminiConfigurationException("Gemini API is not configured."))
                                .when(chatService).sendMessage(any(), eq(AREA_ROLE), any());
                mockMvc.perform(post("/api/chat/message")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"Hi\"}"))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(jsonPath("$.status").value(503));

                doThrow(new GeminiServiceException("Timeout", new SocketTimeoutException("read timed out")))
                                .when(chatService).sendMessage(any(), eq(AREA_ROLE), any());
                mockMvc.perform(post("/api/chat/message")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"Hi\"}"))
                                .andExpect(status().isGatewayTimeout())
                                .andExpect(jsonPath("$.status").value(504));

                doThrow(new GeminiServiceException("Provider error", new RuntimeException("bad gateway")))
                                .when(chatService).sendMessage(any(), eq(AREA_ROLE), any());
                mockMvc.perform(post("/api/chat/message")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"message\":\"Hi\"}"))
                                                                .andExpect(status().isServiceUnavailable())
                                .andExpect(jsonPath("$.status").value(503));

                doThrow(new DataAccessResourceFailureException("jdbc:postgresql://secret"))
                                .when(chatService).getConversations(any(), eq(AREA_ROLE));
                mockMvc.perform(get("/api/chat/history")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, AREA))
                                .andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.status").value(500))
                                .andExpect(jsonPath("$.message")
                                                .value("A database error occurred. Please try again later."));

                doThrow(new ActiveAreaVerificationException("Recruitment unavailable", new RuntimeException("down")))
                                .when(activeAreaAuthorizationService).authorize(eq("recruiter"), any());
                mockMvc.perform(get("/api/chat/history")
                                .header(HttpHeaders.AUTHORIZATION, bearerToken())
                                .header(AREA_HEADER, "recruiter"))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(jsonPath("$.status").value(503));
        }
}