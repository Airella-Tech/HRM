-- Member 1 (RAG ingestion): searchable chunks and their embeddings.
-- Run automatically at startup by RagSchemaInitializer (PostgreSQL only). Safe to run again.
-- ${dimensions} is replaced with rag.embedding.dimensions (default 768).
-- The table rag_documents is created by JPA (entity RagDocument) before this script runs.
-- Requires the pgvector extension: CREATE EXTENSION IF NOT EXISTS vector

CREATE TABLE IF NOT EXISTS rag_chunks (
    id            UUID PRIMARY KEY,
    document_id   UUID NOT NULL REFERENCES rag_documents (id) ON DELETE CASCADE,
    chunk_index   INTEGER NOT NULL,
    page_number   INTEGER,
    heading       VARCHAR(255),
    content       TEXT NOT NULL,
    company_id    BIGINT,
    access_scope  VARCHAR(20) NOT NULL,
    embedding     vector(${dimensions}) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_rag_chunk_position UNIQUE (document_id, chunk_index)
);

CREATE INDEX IF NOT EXISTS idx_rag_chunks_document ON rag_chunks (document_id);

CREATE INDEX IF NOT EXISTS idx_rag_chunks_company_scope ON rag_chunks (company_id, access_scope);
