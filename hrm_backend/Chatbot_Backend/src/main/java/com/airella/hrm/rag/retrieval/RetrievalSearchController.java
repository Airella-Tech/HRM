package com.airella.hrm.rag.retrieval;

import com.airella.hrm.security.UserContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Small search endpoint to see what retrieval returns and tune the threshold.
 * HR_MANAGER and ADMIN only. The answer-writing chat flow calls DocumentRetrievalService directly.
 *
 *   POST /api/chat/retrieval/search   { "question": "...", "area": "HR" }
 */
@RestController
@RequestMapping("/api/chat/retrieval")
public class RetrievalSearchController {

    public record SearchRequest(String question, String area) {
    }

    public record SearchHit(String documentTitle, String fileName, Integer pageNumber,
                            String heading, double score, String preview) {
    }

    private final DocumentRetrievalService retrievalService;

    public RetrievalSearchController(DocumentRetrievalService retrievalService) {
        this.retrievalService = retrievalService;
    }

    @PostMapping("/search")
    public List<SearchHit> search(@AuthenticationPrincipal UserContext user,
                                  @RequestBody SearchRequest request) {
        if (user == null || !(user.hasRole("HR_MANAGER") || user.hasRole("ADMIN"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HR managers and admins can use this endpoint.");
        }
        String area = (request.area() == null || request.area().isBlank()) ? "HR" : request.area();

        return retrievalService.retrieve(user, area, request.question()).stream()
                .map(c -> new SearchHit(
                        c.documentTitle(), c.fileName(), c.pageNumber(), c.heading(), c.score(),
                        c.content().length() > 200 ? c.content().substring(0, 200) + "..." : c.content()))
                .toList();
    }
}