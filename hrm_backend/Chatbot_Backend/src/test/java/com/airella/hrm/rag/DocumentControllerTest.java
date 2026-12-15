package com.airella.hrm.rag;

import com.airella.hrm.config.SecurityConfig;
import com.airella.hrm.exception.GlobalExceptionHandler;
import com.airella.hrm.rag.controller.DocumentController;
import com.airella.hrm.rag.dto.RagDocumentResponse;
import com.airella.hrm.rag.exception.DocumentValidationException;
import com.airella.hrm.rag.exception.EmbeddingServiceException;
import com.airella.hrm.rag.exception.RagExceptionHandler;
import com.airella.hrm.rag.exception.VectorStoreUnavailableException;
import com.airella.hrm.rag.service.DocumentIngestionService;
import com.airella.hrm.security.JwtAuthenticationFilter;
import com.airella.hrm.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
@Import({SecurityConfig.class, JwtService.class, JwtAuthenticationFilter.class,
        GlobalExceptionHandler.class, RagExceptionHandler.class})
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentIngestionService ingestionService;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private String bearer(String role) {
        return "Bearer " + Jwts.builder()
                .setSubject("hr@test.com")
                .claim("userId", 5L)
                .claim("role", role)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes()), SignatureAlgorithm.HS256)
                .compact();
    }

    private static MockMultipartFile file() {
        return new MockMultipartFile("file", "Policy.pdf", "application/pdf", "%PDF-1.7".getBytes());
    }

    private static RagDocumentResponse ready(UUID id) {
        return new RagDocumentResponse(id, "Policy", "Policy.pdf", "PDF", 8, "ALL_EMPLOYEES", "READY",
                3, 12, "gemini-embedding-001", null, Instant.parse("2026-12-14T00:00:00Z"), null);
    }

    @Test
    void uploadWithoutTokenReturns401() throws Exception {
        mockMvc.perform(multipart("/api/chat/documents").file(file())).andExpect(status().isUnauthorized());
    }

    @Test
    void uploadReturns201WithTheDocumentStatus() throws Exception {
        UUID id = UUID.randomUUID();
        when(ingestionService.ingest(any(), any(), eq("Policy"), eq("HR_ONLY"))).thenReturn(ready(id));

        mockMvc.perform(multipart("/api/chat/documents").file(file())
                        .param("title", "Policy").param("accessScope", "HR_ONLY")
                        .header(HttpHeaders.AUTHORIZATION, bearer("HR_MANAGER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.chunkCount").value(12));
    }

    @Test
    void missingFileReturns400() throws Exception {
        mockMvc.perform(multipart("/api/chat/documents")
                        .header(HttpHeaders.AUTHORIZATION, bearer("HR_MANAGER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectedFileReturns400WithTheReason() throws Exception {
        when(ingestionService.ingest(any(), any(), any(), any()))
                .thenThrow(new DocumentValidationException("Unsupported file type. Upload a PDF, DOCX or TXT file."));

        mockMvc.perform(multipart("/api/chat/documents").file(file())
                        .header(HttpHeaders.AUTHORIZATION, bearer("HR_MANAGER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unsupported file type. Upload a PDF, DOCX or TXT file."));
    }

    @Test
    void nonHrUserGets403() throws Exception {
        when(ingestionService.ingest(any(), any(), any(), any()))
                .thenThrow(new AccessDeniedException("no"));

        mockMvc.perform(multipart("/api/chat/documents").file(file())
                        .header(HttpHeaders.AUTHORIZATION, bearer("EMPLOYEE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void embeddingFailureReturns502AndMissingPgvectorReturns503() throws Exception {
        when(ingestionService.ingest(any(), any(), any(), any()))
                .thenThrow(new EmbeddingServiceException("quota exceeded"))
                .thenThrow(new VectorStoreUnavailableException("pgvector missing"));

        mockMvc.perform(multipart("/api/chat/documents").file(file())
                        .header(HttpHeaders.AUTHORIZATION, bearer("HR_MANAGER")))
                .andExpect(status().isBadGateway());
        mockMvc.perform(multipart("/api/chat/documents").file(file())
                        .header(HttpHeaders.AUTHORIZATION, bearer("HR_MANAGER")))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void statusEndpointReturnsTheDocument() throws Exception {
        UUID id = UUID.randomUUID();
        when(ingestionService.getDocument(any(), eq(id))).thenReturn(ready(id));

        mockMvc.perform(get("/api/chat/documents/" + id)
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
    }
}
