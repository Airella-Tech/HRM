
package com.airella.hrm.controller;

import com.airella.hrm.dto.InterviewTemplateRequestDTO;
import com.airella.hrm.dto.InterviewTemplateResponseDTO;
import com.airella.hrm.dto.VacancyInterviewTemplateRequestDTO;
import com.airella.hrm.dto.VacancyInterviewTemplateResponseDTO;
import com.airella.hrm.service.InterviewTemplateService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/recruitment/interview-templates")
public class InterviewTemplateController {

    private final InterviewTemplateService templateService;

    public InterviewTemplateController(
            InterviewTemplateService templateService
    ) {
        this.templateService = templateService;
    }

    // -------------------------------------------------------
    // GET ALL TEMPLATES
    // -------------------------------------------------------

    @GetMapping
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_VIEW')")
    public ResponseEntity<List<InterviewTemplateResponseDTO>>
    getAllTemplates() {

        return ResponseEntity.ok(
                templateService.getAllTemplates()
        );
    }

    // -------------------------------------------------------
    // GET TEMPLATE BY ID
    // Allows template viewers and interview evaluators.
    // -------------------------------------------------------

    @GetMapping("/{id}")
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_VIEW') or @perm.has('INTERVIEW_EVALUATE')")
    public ResponseEntity<InterviewTemplateResponseDTO>
    getTemplateById(@PathVariable Long id) {

        return ResponseEntity.ok(
                templateService.getTemplateById(id)
        );
    }

    // -------------------------------------------------------
    // CREATE TEMPLATE
    // -------------------------------------------------------

    @PostMapping
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_CREATE')")
    public ResponseEntity<InterviewTemplateResponseDTO>
    createTemplate(
            @Valid @RequestBody InterviewTemplateRequestDTO request
    ) {

        InterviewTemplateResponseDTO response =
                templateService.createTemplate(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // -------------------------------------------------------
    // UPDATE TEMPLATE
    // Creates a new template version.
    // -------------------------------------------------------

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_EDIT')")
    public ResponseEntity<InterviewTemplateResponseDTO>
    updateTemplate(
            @PathVariable Long id,
            @Valid @RequestBody InterviewTemplateRequestDTO request
    ) {

        return ResponseEntity.ok(
                templateService.updateTemplate(id, request)
        );
    }

    // -------------------------------------------------------
    // DEACTIVATE TEMPLATE
    // -------------------------------------------------------

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_DELETE')")
    public ResponseEntity<Void> deactivateTemplate(
            @PathVariable Long id
    ) {

        templateService.deactivateTemplate(id);

        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------
    // ASSIGN / REASSIGN TEMPLATE TO VACANCY
    // -------------------------------------------------------

    @PutMapping("/vacancies/{vacancyId}/assign")
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_ASSIGN')")
    public ResponseEntity<VacancyInterviewTemplateResponseDTO>
    assignTemplateToVacancy(
            @PathVariable Long vacancyId,
            @Valid @RequestBody VacancyInterviewTemplateRequestDTO request
    ) {

        return ResponseEntity.ok(
                templateService.assignTemplateToVacancy(
                        vacancyId,
                        request
                )
        );
    }

    // -------------------------------------------------------
    // GET TEMPLATE ASSIGNED TO A VACANCY
    // Allows template viewers and interview evaluators.
    // -------------------------------------------------------

    @GetMapping("/vacancies/{vacancyId}")
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_VIEW') or @perm.has('INTERVIEW_EVALUATE')")
    public ResponseEntity<VacancyInterviewTemplateResponseDTO>
    getVacancyTemplate(
            @PathVariable Long vacancyId
    ) {

        VacancyInterviewTemplateResponseDTO response =
                templateService.getVacancyTemplate(vacancyId);

        if (response == null) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(response);
    }

    // -------------------------------------------------------
    // GET SPECIFIC TEMPLATE VERSION
    // Allows template viewers and interview evaluators.
    // -------------------------------------------------------

    @GetMapping("/versions/{versionId}")
    @PreAuthorize("@perm.has('INTERVIEW_TEMPLATE_VIEW') or @perm.has('INTERVIEW_EVALUATE')")
    public ResponseEntity<InterviewTemplateResponseDTO>
    getTemplateVersion(@PathVariable Long versionId) {

        return ResponseEntity.ok(
                templateService.getTemplateVersion(versionId)
        );
    }
}
