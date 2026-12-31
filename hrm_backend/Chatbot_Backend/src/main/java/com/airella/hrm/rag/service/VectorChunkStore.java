package com.airella.hrm.rag.service;

import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.rag.exception.VectorStoreUnavailableException;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * M1.5 - writes chunks and their vectors to PostgreSQL (table rag_chunks, pgvector column "embedding").
 *
 * Member 2 reads the same table, for example:
 *   SELECT id, document_id, heading, page_number, content
 *   FROM rag_chunks
 *   WHERE company_id = ? AND access_scope IN (...)
 *   ORDER BY embedding &lt;=&gt; CAST(? AS vector) LIMIT ?
 */
@Service
public class VectorChunkStore {

    private static final String INSERT = "INSERT INTO rag_chunks "
            + "(id, document_id, chunk_index, page_number, heading, content, company_id, access_scope, embedding) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS vector))";

    private final JdbcTemplate jdbc;
    private final AtomicBoolean available = new AtomicBoolean(false);

    public VectorChunkStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Set by RagSchemaInitializer once pgvector and the table are ready. */
    public void setAvailable(boolean value) {
        available.set(value);
    }

    public boolean isAvailable() {
        return available.get();
    }

    public void requireAvailable() {
        if (!available.get()) {
            throw new VectorStoreUnavailableException(
                    "The vector database (pgvector) is not set up. Ask an administrator to install the "
                            + "pgvector extension in the chatbot database and restart the chatbot service.");
        }
    }

    /** All chunks of one document are saved together or not at all. */
    @Transactional
    public void saveChunks(UUID documentId, Long companyId, AccessScope scope,
                           List<TextChunk> chunks, List<float[]> vectors) {
        requireAvailable();
        if (chunks.size() != vectors.size()) {
            throw new IllegalArgumentException("Every chunk needs exactly one vector.");
        }
        jdbc.batchUpdate(INSERT, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                TextChunk c = chunks.get(i);
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, documentId);
                ps.setInt(3, c.index());
                if (c.pageNumber() == null) ps.setNull(4, Types.INTEGER); else ps.setInt(4, c.pageNumber());
                if (c.heading() == null) ps.setNull(5, Types.VARCHAR); else ps.setString(5, c.heading());
                ps.setString(6, c.content());
                if (companyId == null) ps.setNull(7, Types.BIGINT); else ps.setLong(7, companyId);
                ps.setString(8, scope.name());
                ps.setString(9, toVectorLiteral(vectors.get(i)));
            }

            @Override
            public int getBatchSize() {
                return chunks.size();
            }
        });
    }

    public int countChunks(UUID documentId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rag_chunks WHERE document_id = ?", Integer.class, documentId);
        return n == null ? 0 : n;
    }

    /** pgvector text format: [0.1,0.2,...] */
    static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    /**
     * Delete all vector chunks belonging to a document.
     */
    @Transactional
    public int deleteChunks(UUID documentId) {
        requireAvailable();

        return jdbc.update(
                "DELETE FROM rag_chunks WHERE document_id = ?",
                documentId
        );
    }
}
