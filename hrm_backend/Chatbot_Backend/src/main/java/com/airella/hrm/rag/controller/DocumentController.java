package com.airella.hrm.rag.controller;

import com.airella.hrm.rag.dto.RagDocumentResponse;
import com.airella.hrm.rag.service.DocumentIngestionService;
import com.airella.hrm.security.UserContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.DeleteMapping;

import java.util.UUID;
import java.util.List;

/**
 * The agreed backend interface for Member 3's document UI (Member 1 owns only upload + status).
 *
 *   POST /api/chat/documents        multipart: file (required), title (optional), accessScope (optional)
 *   GET  /api/chat/documents/{id}   status of one document
 *
 * Identity always comes from the verified JWT. Only HR_MANAGER and ADMIN are allowed.
 */
@RestController
@RequestMapping("/api/chat/documents")
public class DocumentController {

    private final DocumentIngestionService ingestionService;

    public DocumentController(DocumentIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<RagDocumentResponse> upload(
            @AuthenticationPrincipal UserContext user,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "accessScope", required = false) String accessScope
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ingestionService.ingest(user, file, title, accessScope));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RagDocumentResponse> get(
            @AuthenticationPrincipal UserContext user,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ingestionService.getDocument(user, id));
    }

    @GetMapping
    public ResponseEntity<List<RagDocumentResponse>> list(
            @AuthenticationPrincipal UserContext user
    ) {
        return ResponseEntity.ok(ingestionService.listDocuments(user));
    }
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserContext user,
            @PathVariable UUID id
    ) {
        ingestionService.deleteDocument(user, id);
        return ResponseEntity.noContent().build();
    }
}
