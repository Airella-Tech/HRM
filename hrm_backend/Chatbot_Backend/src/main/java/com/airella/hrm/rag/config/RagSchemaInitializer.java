package com.airella.hrm.rag.config;

import com.airella.hrm.rag.service.VectorChunkStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;

/**
 * M1.5 - prepares pgvector at startup: creates the extension and the rag_chunks table if needed and
 * checks that the table's vector size matches rag.embedding.dimensions.
 * It never stops the application: if pgvector is missing, the chatbot still starts and only document
 * upload answers 503 with a clear message. Non-PostgreSQL databases (the H2 test database) are skipped.
 */
@Component
public class RagSchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RagSchemaInitializer.class);

    private final JdbcTemplate jdbc;
    private final RagProperties props;
    private final VectorChunkStore store;

    public RagSchemaInitializer(JdbcTemplate jdbc, RagProperties props, VectorChunkStore store) {
        this.jdbc = jdbc;
        this.props = props;
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.isEnabled()) {
            log.info("RAG ingestion is disabled (rag.enabled=false).");
            return;
        }
        try {
            String product = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
            if (product == null || !product.toLowerCase().contains("postgres")) {
                log.info("RAG vector storage skipped: database is {}, pgvector needs PostgreSQL.", product);
                return;
            }
            int dims = props.getEmbedding().getDimensions();

            jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector");

            String script = StreamUtils.copyToString(
                    new ClassPathResource("rag/rag-schema.sql").getInputStream(), StandardCharsets.UTF_8)
                    .replace("${dimensions}", String.valueOf(dims));
            for (String statement : splitStatements(script)) {
                jdbc.execute(statement);
            }

            Integer existing = jdbc.queryForObject(
                    "SELECT atttypmod FROM pg_attribute "
                            + "WHERE attrelid = 'rag_chunks'::regclass AND attname = 'embedding'", Integer.class);
            if (existing != null && existing != dims) {
                log.error("rag_chunks.embedding is vector({}) but rag.embedding.dimensions is {}. "
                        + "Document upload is disabled until they match.", existing, dims);
                return;
            }

            // HNSW indexes support up to 2000 dimensions.
            if (dims <= 2000) {
                try {
                    jdbc.execute("CREATE INDEX IF NOT EXISTS idx_rag_chunks_embedding "
                            + "ON rag_chunks USING hnsw (embedding vector_cosine_ops)");
                } catch (Exception ex) {
                    log.warn("Vector index not created (searches still work, only slower): {}", ex.getMessage());
                }
            }
            store.setAvailable(true);
            log.info("RAG vector storage ready (table rag_chunks, vector({})).", dims);
        } catch (Exception ex) {
            log.error("RAG vector storage is NOT available. Install the pgvector extension for PostgreSQL and "
                    + "make sure the database user may run CREATE EXTENSION. Cause: {}", ex.getMessage());
        }
    }

    /** Removes "--" comment lines and splits on semicolons. */
    static java.util.List<String> splitStatements(String script) {
        StringBuilder cleaned = new StringBuilder();
        for (String line : script.split("\n")) {
            if (!line.strip().startsWith("--")) cleaned.append(line).append('\n');
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String s : cleaned.toString().split(";")) {
            if (!s.isBlank()) out.add(s.strip());
        }
        return out;
    }
}
