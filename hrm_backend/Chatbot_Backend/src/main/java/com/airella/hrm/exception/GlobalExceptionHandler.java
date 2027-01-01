package com.airella.hrm.exception;

import com.airella.hrm.dto.ErrorResponse;
import com.airella.hrm.tools.ToolDeniedException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeoutException;

/**
 * Centralized exception handler returning sanitized, consistent JSON error responses
 * without exposing stack traces, API keys, JWTs, or database internals.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(error.getField(), error.getDefaultMessage());
        }
        log.warn("Request validation failed: {}", fieldErrors);
        return build(HttpStatus.BAD_REQUEST, null, "Validation failed.", fieldErrors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleHandlerMethodValidation(HandlerMethodValidationException ex) {
        log.warn("Method parameter validation failed: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, null, "Invalid request parameter.", null);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        log.warn("Constraint violation: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, null, "Invalid request value.", null);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, IllegalArgumentException.class})
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex) {
        log.warn("Bad request ({}): {}", ex.getClass().getSimpleName(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, null, "Invalid request payload or parameter format.", null);
    }

    @ExceptionHandler({ConversationAccessDeniedException.class, ToolDeniedException.class, AccessDeniedException.class})
    public ResponseEntity<ErrorResponse> handleForbidden(RuntimeException ex) {
        log.warn("Access denied ({}): {}", ex.getClass().getSimpleName(), ex.getMessage());
        return build(HttpStatus.FORBIDDEN, null, "You do not have permission to access this resource.", null);
    }

    @ExceptionHandler(ConversationNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleConversationNotFound(ConversationNotFoundException ex) {
        log.warn("Conversation not found or not owned: {}", ex.getMessage());
        return build(HttpStatus.NOT_FOUND, null, ex.getMessage(), null);
    }

        @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimit(RateLimitExceededException ex) {
        log.warn("Rate limit exceeded: {}", ex.getMessage());
            return build(HttpStatus.TOO_MANY_REQUESTS,
                    null,
                    "You are sending messages too quickly. Please wait a moment and try again.",
                    null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException ex) {
        log.warn("Route not found: {}", ex.getResourcePath());
        return build(HttpStatus.NOT_FOUND, null, "Requested endpoint was not found.", null);
    }

    @ExceptionHandler(ActiveAreaVerificationException.class)
    public ResponseEntity<ErrorResponse> handleAreaVerification(
            ActiveAreaVerificationException ex
    ) {
        log.error("Active area verification failed: {}", ex.getMessage());

        return build(
                HttpStatus.SERVICE_UNAVAILABLE,
                null,
                "Unable to verify Recruitment access. Please try again.",
                null
        );
    }

    @ExceptionHandler(GeminiConfigurationException.class)
    public ResponseEntity<ErrorResponse> handleGeminiConfig(GeminiConfigurationException ex) {
        log.error("Gemini configuration unavailable: {}", ex.getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE, null, ex.getMessage(), null);
    }

    @ExceptionHandler(GeminiServiceException.class)
    public ResponseEntity<ErrorResponse> handleGeminiFailure(GeminiServiceException ex) {

        if (isTimeout(ex)) {
            log.error("Gemini request timed out: {}", ex.getMessage());

            return build(
                    HttpStatus.GATEWAY_TIMEOUT,
                    null,
                    "AI service timed out. Please try again.",
                    null
            );
        }

        log.error("Gemini provider failure: {}", ex.getMessage(), ex);

        return build(
                HttpStatus.SERVICE_UNAVAILABLE,
                null,
                "AI assistant is temporarily unavailable. Please try again in a few moments.",
                null
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.error("Database constraint violation", ex);
        return build(HttpStatus.CONFLICT, null, "Unable to save data due to a conflict.", null);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleDataAccess(DataAccessException ex) {
        log.error("Database access failure", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, null, "A database error occurred. Please try again later.", null);
    }

    @ExceptionHandler(ChatLimitException.class)
    public ResponseEntity<ErrorResponse> handleChatLimit(ChatLimitException ex) {
        log.warn("Chat limit reached: {}", ex.getMessage());
        return build(
                ex.getStatus(),
                ex.getCode(),
                ex.getMessage(),
                null
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unexpected internal error", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, null, "An unexpected error occurred. Please try again later.", null);
    }

    private ResponseEntity<ErrorResponse> build(
            HttpStatus status,
            String code,
            String message,
            Map<String, String> fieldErrors
    ) {
        ErrorResponse body = new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                fieldErrors
        );
        return ResponseEntity.status(status).body(body);
    }

    private boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof TimeoutException || current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

}
