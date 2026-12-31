package com.airella.hrm.rag.retrieval;

import java.util.UUID;

/** One piece of a document that matches a question. Member 3 turns this into the answer and its source. */
public record RetrievedChunk(
        UUID chunkId,
        UUID documentId,
        String documentTitle,
        String fileName,
        Integer pageNumber,
        String heading,
        String content,
        double score) {
}