package com.airella.hrm.rag.retrieval;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.rag.exception.VectorStoreUnavailableException;
import com.airella.hrm.rag.service.CompanyIdResolver;
import com.airella.hrm.rag.service.EmbeddingService;
import com.airella.hrm.rag.service.VectorChunkStore;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.AuditService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentRetrievalServiceTest {

    @Mock private JdbcTemplate jdbc;
    @Mock private EmbeddingService embeddingService;
    @Mock private VectorChunkStore vectorStore;
    @Mock private CompanyIdResolver companyIdResolver;
    @Mock private AuditService auditService;

    private final UserContext employee = new UserContext("jwt", 7L, "e@test.com", "EMPLOYEE");

    private DocumentRetrievalService service() {
        return new DocumentRetrievalService(jdbc, embeddingService, vectorStore,
                new RagAccessPolicy(), companyIdResolver, new RagRetrievalProperties(), auditService);
    }

    private RetrievedChunk chunk(double score) {
        return new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), "Leave Policy", "leave.pdf",
                3, "Annual leave", "Employees get 14 days.", score);
    }

    @Test
    void blankQuestionDoesNothing() {
        assertThat(service().retrieve(employee, "EMPLOYEE", "   ")).isEmpty();
        verifyNoInteractions(embeddingService, jdbc);
    }

    @Test
    void noAreaMeansNoAccessAndNoDatabaseCall() {
        assertThat(service().retrieve(employee, null, "How many leave days?")).isEmpty();
        verifyNoInteractions(embeddingService, jdbc);
    }

    @Test
    void weakMatchesAreDroppedByTheSimilarityThreshold() {
        when(embeddingService.embedQuery(anyString())).thenReturn(new float[]{0.1f, 0.2f});
        when(jdbc.query(anyString(), any(PreparedStatementSetter.class),
                ArgumentMatchers.<RowMapper<RetrievedChunk>>any()))
                .thenReturn(List.of(chunk(0.90), chunk(0.30)));

        List<RetrievedChunk> result = service().retrieve(employee, "EMPLOYEE", "How many leave days?");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).score()).isEqualTo(0.90);
    }

    @Test
    void searchIsAuditedWithoutTheQuestionText() {
        when(embeddingService.embedQuery(anyString())).thenReturn(new float[]{0.1f});
        when(jdbc.query(anyString(), any(PreparedStatementSetter.class),
                ArgumentMatchers.<RowMapper<RetrievedChunk>>any()))
                .thenReturn(List.of(chunk(0.80)));

        service().retrieve(employee, "EMPLOYEE", "secret question text");

        verify(auditService).record(eq(employee), eq("rag_retrieval"),
                org.mockito.ArgumentMatchers.argThat(d -> !d.toString().contains("secret question text")),
                eq(AuditLog.Outcome.SUCCESS), any());
    }

    @Test
    void missingVectorDatabaseIsReportedNotHidden() {
        doThrow(new VectorStoreUnavailableException("pgvector missing")).when(vectorStore).requireAvailable();

        assertThatThrownBy(() -> service().retrieve(employee, "EMPLOYEE", "leave days?"))
                .isInstanceOf(VectorStoreUnavailableException.class);
        verifyNoInteractions(embeddingService);
    }
        @Test
    void chunksFarBelowTheBestMatchAreDropped() {
        when(embeddingService.embedQuery(anyString())).thenReturn(new float[]{0.1f});
        when(jdbc.query(anyString(), any(PreparedStatementSetter.class),
                ArgumentMatchers.<RowMapper<RetrievedChunk>>any()))
                .thenReturn(List.of(chunk(0.80), chunk(0.78), chunk(0.70)));

        List<RetrievedChunk> result = service().retrieve(employee, "EMPLOYEE", "How many leave days?");

        assertThat(result).extracting(RetrievedChunk::score).containsExactly(0.80, 0.78);
    }
}