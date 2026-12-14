package com.airella.hrm.rag.dto;

import com.airella.hrm.rag.entity.RagDocument;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

/** Returned to the document upload / status API (used by Member 3's UI). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RagDocumentResponse(
        UUID id,
        String title,
        String fileName,
        String fileType,
        long fileSizeBytes,
        String accessScope,
        String status,
        Integer pageCount,
        Integer chunkCount,
        String embeddingModel,
        String errorMessage,
        Instant createdAt,
        Instant processedAt
) {
    public static RagDocumentResponse from(RagDocument d) {
        return new RagDocumentResponse(
                d.getId(), d.getTitle(), d.getOriginalFilename(), d.getFileType().name(),
                d.getFileSizeBytes(), d.getAccessScope().name(), d.getStatus().name(),
                d.getPageCount(), d.getChunkCount(), d.getEmbeddingModel(), d.getErrorMessage(),
                d.getCreatedAt(), d.getProcessedAt());
    }
}
