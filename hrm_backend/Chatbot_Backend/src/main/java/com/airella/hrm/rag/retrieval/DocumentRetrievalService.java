package com.airella.hrm.rag.retrieval;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.rag.service.CompanyIdResolver;
import com.airella.hrm.rag.service.EmbeddingService;
import com.airella.hrm.rag.service.VectorChunkStore;
import com.airella.hrm.security.InputSanitizer;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.AuditService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Finds the document chunks that best answer a question, for one user.
 * Access rules are applied INSIDE the database query, so text the user may not read never leaves the database.
 */
@Service
public class DocumentRetrievalService {

    private static final String SQL = """
            SELECT c.id, c.document_id, d.title, d.original_filename,
                   c.page_number, c.heading, c.content,
                   1 - (c.embedding <=> CAST(? AS vector)) AS similarity
            FROM rag_chunks c
            JOIN rag_documents d ON d.id = c.document_id
            WHERE d.status = 'READY'
              AND c.company_id IS NOT DISTINCT FROM CAST(? AS BIGINT)
              AND c.access_scope IN (%s)
            ORDER BY c.embedding <=> CAST(? AS vector)
            LIMIT ?
            """;

    private final JdbcTemplate jdbc;
    private final EmbeddingService embeddingService;
    private final VectorChunkStore vectorStore;
    private final RagAccessPolicy accessPolicy;
    private final CompanyIdResolver companyIdResolver;
    private final RagRetrievalProperties props;
    private final AuditService auditService;

    public DocumentRetrievalService(JdbcTemplate jdbc,
                                    EmbeddingService embeddingService,
                                    VectorChunkStore vectorStore,
                                    RagAccessPolicy accessPolicy,
                                    CompanyIdResolver companyIdResolver,
                                    RagRetrievalProperties props,
                                    AuditService auditService) {
        this.jdbc = jdbc;
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
        this.accessPolicy = accessPolicy;
        this.companyIdResolver = companyIdResolver;
        this.props = props;
        this.auditService = auditService;
    }

    /**
     * @param user       the verified user (role and company come from the JWT)
     * @param activeArea the verified chat area, for example "EMPLOYEE" or "HR"
     * @param question   the user's question
     * @return the most relevant chunks the user may read, best first; empty if none are good enough
     */
    public List<RetrievedChunk> retrieve(UserContext user, String activeArea, String question) {
        String text = InputSanitizer.clean(question);
        if (text.isEmpty()) {
            return List.of();
        }

        Set<AccessScope> scopes = accessPolicy.allowedScopes(user, activeArea);
        if (scopes.isEmpty()) {
            return List.of();
        }

        vectorStore.requireAvailable();

        Long companyId = companyIdResolver.resolve(user);
        int limit = Math.max(1, Math.min(props.getTopK(), props.getMaxTopK()));
        String vector = toVectorLiteral(embeddingService.embedQuery(text));
        String placeholders = scopes.stream().map(s -> "?").collect(Collectors.joining(", "));

        List<RetrievedChunk> found = jdbc.query(SQL.formatted(placeholders), ps -> {
            int i = 1;
            ps.setString(i++, vector);
            if (companyId == null) {
                ps.setNull(i++, Types.BIGINT);
            } else {
                ps.setLong(i++, companyId);
            }
            for (AccessScope scope : scopes) {
                ps.setString(i++, scope.name());
            }
            ps.setString(i++, vector);
            ps.setInt(i, limit);
        }, (rs, rowNum) -> {
            int page = rs.getInt("page_number");
            Integer pageNumber = rs.wasNull() ? null : page;
            return new RetrievedChunk(
                    rs.getObject("id", UUID.class),
                    rs.getObject("document_id", UUID.class),
                    rs.getString("title"),
                    rs.getString("original_filename"),
                    pageNumber,
                    rs.getString("heading"),
                    rs.getString("content"),
                    rs.getDouble("similarity"));
        });

                // The query returns best first, so the first row is the best match.
        double best = found.isEmpty() ? 0 : found.get(0).score();
        List<RetrievedChunk> results = found.stream()
                .filter(chunk -> chunk.score() >= props.getMinSimilarity())
                .filter(chunk -> chunk.score() >= best - props.getMaxScoreGap())
                .toList();

        audit(user, activeArea, text, results);
        return results;
    }

    /** The audit log records who searched and which documents were used, never the question or the text. */
    private void audit(UserContext user, String activeArea, String question, List<RetrievedChunk> results) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("area", activeArea);
        details.put("questionLength", question.length());
        details.put("chunks", results.size());
        details.put("documentIds", results.stream()
                .map(r -> r.documentId().toString()).distinct().toList());
        auditService.record(user, "rag_retrieval", details, AuditLog.Outcome.SUCCESS, null);
    }

    /** pgvector text format: [0.1,0.2,...] */
    private static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}