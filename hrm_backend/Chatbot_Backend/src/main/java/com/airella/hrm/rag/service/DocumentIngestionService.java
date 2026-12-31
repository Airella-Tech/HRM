package com.airella.hrm.rag.service;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.dto.RagDocumentResponse;
import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.rag.entity.DocumentStatus;
import com.airella.hrm.rag.entity.RagDocument;
import com.airella.hrm.rag.exception.DocumentNotFoundException;
import com.airella.hrm.rag.exception.DocumentProcessingException;
import com.airella.hrm.rag.exception.DocumentValidationException;
import com.airella.hrm.rag.exception.DuplicateDocumentException;
import com.airella.hrm.rag.exception.EmbeddingServiceException;
import com.airella.hrm.rag.exception.VectorStoreUnavailableException;
import com.airella.hrm.rag.repository.RagDocumentRepository;
import com.airella.hrm.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * M1.1 - the ingestion pipeline:
 * validate -> extract text -> chunk -> embed -> store in pgvector.
 * Only HR managers and admins may upload. The document record always ends as READY or FAILED, and
 * chunks are stored only when every chunk was embedded successfully (nothing half-saved).
 */
@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final RagProperties props;
    private final DocumentValidationService validation;
    private final DocumentExtractionService extraction;
    private final DocumentChunkingService chunking;
    private final EmbeddingService embedding;
    private final VectorChunkStore store;
    private final RagDocumentRepository repository;
    private final CompanyIdResolver companyResolver;

    public DocumentIngestionService(RagProperties props,
                                    DocumentValidationService validation,
                                    DocumentExtractionService extraction,
                                    DocumentChunkingService chunking,
                                    EmbeddingService embedding,
                                    VectorChunkStore store,
                                    RagDocumentRepository repository,
                                    CompanyIdResolver companyResolver) {
        this.props = props;
        this.validation = validation;
        this.extraction = extraction;
        this.chunking = chunking;
        this.embedding = embedding;
        this.store = store;
        this.repository = repository;
        this.companyResolver = companyResolver;
    }

    public RagDocumentResponse ingest(UserContext user, MultipartFile file, String title, String accessScope) {
        if (!props.isEnabled()) {
            throw new VectorStoreUnavailableException("Document ingestion is turned off.");
        }
        requireUploader(user);
        AccessScope scope = AccessScope.parse(accessScope);
        if (scope == AccessScope.ADMIN_ONLY && !user.hasRole("ADMIN")) {
            throw new AccessDeniedException("Only an admin can upload admin-only documents.");
        }

        ValidatedUpload upload = validation.validate(file);
        store.requireAvailable();   // fail early, before spending embedding quota

        Long companyId = companyResolver.resolve(user);
        String hash = sha256(upload.bytes());
        (companyId == null
                ? repository.findFirstByContentHashAndStatusAndCompanyIdIsNull(hash, DocumentStatus.READY)
                : repository.findFirstByContentHashAndStatusAndCompanyId(hash, DocumentStatus.READY, companyId))
                .ifPresent(existing -> {
                    throw new DuplicateDocumentException(
                            "This file was already uploaded as \"" + existing.getTitle() + "\".");
                });

        RagDocument doc = new RagDocument();
        doc.setTitle(cleanTitle(title, upload.fileName()));
        doc.setOriginalFilename(upload.fileName());
        doc.setFileType(upload.type());
        doc.setFileSizeBytes(upload.bytes().length);
        doc.setContentHash(hash);
        doc.setCompanyId(companyId);
        doc.setAccessScope(scope);
        doc.setStatus(DocumentStatus.PROCESSING);
        doc.setUploadedByUserId(user.userId());
        doc = repository.save(doc);

        try {
            List<ExtractedPage> pages = extraction.extract(upload);
            List<TextChunk> chunks = chunking.chunk(pages);
            if (chunks.isEmpty()) {
                throw new DocumentProcessingException("No searchable text sections were found in the document.");
            }
            List<float[]> vectors = embedding.embedDocuments(
                    chunks.stream().map(TextChunk::embeddingText).toList());
            store.saveChunks(doc.getId(), companyId, scope, chunks, vectors);

            doc.setStatus(DocumentStatus.READY);
            doc.setPageCount(pages.stream().map(ExtractedPage::pageNumber)
                    .filter(Objects::nonNull).max(Integer::compare).orElse(null));
            doc.setChunkCount(chunks.size());
            doc.setEmbeddingModel(embedding.modelName());
            doc.setProcessedAt(Instant.now());
            doc = repository.save(doc);
            log.info("Document {} ingested: {} chunks, type {}", doc.getId(), chunks.size(), doc.getFileType());
            return RagDocumentResponse.from(doc);
        } catch (RuntimeException ex) {
            markFailed(doc, ex);
            throw ex;
        }
    }

    /** Status of one document (so the UI can check the result). Same company only. */
    public RagDocumentResponse getDocument(UserContext user, UUID id) {
        requireUploader(user);
        Long companyId = companyResolver.resolve(user);
        return repository.findById(id)
                .filter(d -> Objects.equals(d.getCompanyId(), companyId))
                .map(RagDocumentResponse::from)
                .orElseThrow(() -> new DocumentNotFoundException("Document not found."));
    }

    /**
     * List all documents belonging to the current user's company.
     * Newest documents appear first.
     */
    public List<RagDocumentResponse> listDocuments(UserContext user) {
        requireUploader(user);

        Long companyId = companyResolver.resolve(user);

        List<RagDocument> documents = companyId == null
                ? repository.findAllByCompanyIdIsNullOrderByCreatedAtDesc()
                : repository.findAllByCompanyIdOrderByCreatedAtDesc(companyId);

        return documents.stream()
                .map(RagDocumentResponse::from)
                .toList();
    }

    private void requireUploader(UserContext user) {
        if (user == null || user.userId() == null || !user.hasRole("HR_MANAGER", "ADMIN")) {
            throw new AccessDeniedException("Only HR managers and admins can manage documents.");
        }
    }

    private void markFailed(RagDocument doc, RuntimeException ex) {
        boolean safeMessage = ex instanceof DocumentProcessingException
                || ex instanceof EmbeddingServiceException
                || ex instanceof DocumentValidationException
                || ex instanceof VectorStoreUnavailableException;
        String message = safeMessage ? ex.getMessage() : "Unexpected error while processing the document.";
        try {
            doc.setStatus(DocumentStatus.FAILED);
            doc.setErrorMessage(message.length() > 500 ? message.substring(0, 500) : message);
            doc.setProcessedAt(Instant.now());
            repository.save(doc);
        } catch (RuntimeException saveError) {
            log.error("Could not record the failure of document {}", doc.getId(), saveError);
        }
    }

    private static String cleanTitle(String title, String fileName) {
        String t = title == null ? "" : title.replaceAll("\\p{Cntrl}", "").trim();
        if (t.isEmpty()) {
            int dot = fileName.lastIndexOf('.');
            t = dot > 0 ? fileName.substring(0, dot) : fileName;
        }
        return t.length() > 255 ? t.substring(0, 255) : t;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * Delete a document and all its associated vector chunks.
     */
    @Transactional
    public void deleteDocument(UserContext user, UUID id) {
        requireUploader(user);

        Long companyId = companyResolver.resolve(user);

        RagDocument document = repository.findById(id)
                .filter(d -> Objects.equals(d.getCompanyId(), companyId))
                .orElseThrow(() ->
                        new DocumentNotFoundException("Document not found."));

        if (document.getStatus() == DocumentStatus.PROCESSING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot delete a document while it is being processed."
            );
        }

        store.deleteChunks(id);
        repository.delete(document);
    }
}
