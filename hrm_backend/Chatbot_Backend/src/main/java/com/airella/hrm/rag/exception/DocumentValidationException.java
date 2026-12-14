package com.airella.hrm.rag.exception;

public class DocumentValidationException extends RuntimeException {
    public DocumentValidationException(String message) { super(message); }
    public DocumentValidationException(String message, Throwable cause) { super(message, cause); }
}
