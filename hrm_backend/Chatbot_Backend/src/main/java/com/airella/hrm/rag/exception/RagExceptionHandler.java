package com.airella.hrm.rag.exception;

import com.airella.hrm.dto.ErrorResponse;
import com.airella.hrm.rag.controller.DocumentController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.Instant;

/**
 * Error mapping for the document API only (assignableTypes), so the shared
 * GlobalExceptionHandler does not need to change. Messages are safe to show to users.
 */
@RestControllerAdvice(assignableTypes = DocumentController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RagExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(RagExceptionHandler.class);

    @ExceptionHandler(DocumentValidationException.class)
    public ResponseEntity<ErrorResponse> validation(DocumentValidationException ex) {
        log.warn("Document rejected: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ErrorResponse> missingPart(Exception ex) {
        return build(HttpStatus.BAD_REQUEST, "A file must be sent in the multipart field named 'file'.");
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> multipart(MultipartException ex) {
        log.warn("Multipart error: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, "The upload could not be read. Send the file as multipart/form-data.");
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(DocumentNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DuplicateDocumentException.class)
    public ResponseEntity<ErrorResponse> duplicate(DuplicateDocumentException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DocumentProcessingException.class)
    public ResponseEntity<ErrorResponse> processing(DocumentProcessingException ex) {
        log.warn("Document could not be processed: {}", ex.getMessage());
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    @ExceptionHandler(EmbeddingServiceException.class)
    public ResponseEntity<ErrorResponse> embedding(EmbeddingServiceException ex) {
        log.error("Embedding failure: {}", ex.getMessage());
        return build(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    @ExceptionHandler(VectorStoreUnavailableException.class)
    public ResponseEntity<ErrorResponse> vectorStore(VectorStoreUnavailableException ex) {
        log.error("Vector store unavailable: {}", ex.getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    private ResponseEntity<ErrorResponse> build(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                null,
                message,
                null
        ));
    }
}
