
package com.airella.hrm.service;

import com.airella.hrm.dto.InterviewTemplateRequestDTO;
import com.airella.hrm.dto.InterviewTemplateResponseDTO;
import com.airella.hrm.dto.VacancyInterviewTemplateRequestDTO;
import com.airella.hrm.dto.VacancyInterviewTemplateResponseDTO;
import com.airella.hrm.exception.BusinessException;
import com.airella.hrm.exception.ResourceNotFoundException;
import com.airella.hrm.model.InterviewTemplate;
import com.airella.hrm.model.InterviewTemplateVersion;
import com.airella.hrm.model.InterviewTemplateRound;
import com.airella.hrm.model.InterviewTemplateCriteria;
import com.airella.hrm.model.JobVacancy;
import com.airella.hrm.model.VacancyInterviewTemplate;
import com.airella.hrm.repository.InterviewTemplateRepository;
import com.airella.hrm.repository.InterviewTemplateVersionRepository;
import com.airella.hrm.repository.InterviewTemplateRoundRepository;
import com.airella.hrm.repository.InterviewTemplateCriteriaRepository;
import com.airella.hrm.repository.JobVacancyRepository;
import com.airella.hrm.repository.VacancyInterviewTemplateRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@Transactional
public class InterviewTemplateService {

    private final InterviewTemplateRepository templateRepository;
    private final InterviewTemplateVersionRepository versionRepository;
    private final InterviewTemplateRoundRepository roundRepository;
    private final InterviewTemplateCriteriaRepository criteriaRepository;
    private final JobVacancyRepository jobVacancyRepository;
    private final VacancyInterviewTemplateRepository vacancyTemplateRepository;
    private final AuthService authService;
    private final AuditService auditService;

    public InterviewTemplateService(
            InterviewTemplateRepository templateRepository,
            InterviewTemplateVersionRepository versionRepository,
            InterviewTemplateRoundRepository roundRepository,
            InterviewTemplateCriteriaRepository criteriaRepository,
            JobVacancyRepository jobVacancyRepository,
            VacancyInterviewTemplateRepository vacancyTemplateRepository,
            AuthService authService,
            AuditService auditService
    ) {
        this.templateRepository = templateRepository;
        this.versionRepository = versionRepository;
        this.roundRepository = roundRepository;
        this.criteriaRepository = criteriaRepository;
        this.jobVacancyRepository = jobVacancyRepository;
        this.vacancyTemplateRepository = vacancyTemplateRepository;
        this.authService = authService;
        this.auditService = auditService;
    }

    // -------------------------------------------------------
    // CREATE TEMPLATE
    // -------------------------------------------------------

    public InterviewTemplateResponseDTO createTemplate(
            InterviewTemplateRequestDTO request
    ) {

        Long companyId = authService.getCurrentCompanyId();

        validateRequest(request);

        if (templateRepository.existsByCompanyIdAndNameIgnoreCase(
                companyId, request.name().trim())) {
            throw new BusinessException(
                    "An interview template with this name already exists."
            );
        }

        InterviewTemplate template = new InterviewTemplate();
        template.setCompanyId(companyId);
        template.setName(request.name().trim());
        template.setDescription(request.description());
        template.setActive(true);

        template = templateRepository.save(template);

        InterviewTemplateVersion version =
                createVersion(template, request, 1);

        auditService.logAction(
                "CREATE",
                "InterviewTemplate",
                template.getId(),
                "Created interview template: " + template.getName(),
                authService.getCurrentCompanyRef()
        );

        return buildResponse(template, version);
    }

    // -------------------------------------------------------
    // GET ALL COMPANY TEMPLATES
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public List<InterviewTemplateResponseDTO> getAllTemplates() {

        Long companyId = authService.getCurrentCompanyId();

        return templateRepository.findAllByCompanyId(companyId)
                .stream()
                .map(template -> {

                    InterviewTemplateVersion version =
                            versionRepository
                                    .findTopByTemplate_IdOrderByVersionNumberDesc(
                                            template.getId()
                                    )
                                    .orElseThrow(() -> new BusinessException(
                                            "No version found for template: "
                                                    + template.getName()
                                    ));

                    return buildResponse(template, version);
                })
                .toList();
    }

    // -------------------------------------------------------
    // GET TEMPLATE BY ID
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public InterviewTemplateResponseDTO getTemplateById(Long templateId) {

        Long companyId = authService.getCurrentCompanyId();

        InterviewTemplate template =
                findTemplate(templateId, companyId);

        InterviewTemplateVersion version =
                versionRepository
                        .findTopByTemplate_IdOrderByVersionNumberDesc(
                                templateId
                        )
                        .orElseThrow(() -> new BusinessException(
                                "No version found for this interview template."
                        ));

        return buildResponse(template, version);
    }

    // -------------------------------------------------------
    // GET SPECIFIC TEMPLATE VERSION
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public InterviewTemplateResponseDTO getTemplateVersion(Long versionId) {

        Long companyId = authService.getCurrentCompanyId();

        InterviewTemplateVersion version = versionRepository
                .findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "InterviewTemplateVersion",
                        "id",
                        versionId
                ));

        // Verify that the version belongs to the authenticated company.
        InterviewTemplate template = findTemplate(
                version.getTemplate().getId(),
                companyId
        );

        return buildResponse(template, version);
    }

    // -------------------------------------------------------
    // UPDATE TEMPLATE - CREATE A NEW VERSION
    // -------------------------------------------------------

    public InterviewTemplateResponseDTO updateTemplate(
            Long templateId,
            InterviewTemplateRequestDTO request
    ) {

        Long companyId = authService.getCurrentCompanyId();

        InterviewTemplate template =
                findTemplate(templateId, companyId);

        if (!Boolean.TRUE.equals(template.getActive())) {
            throw new BusinessException(
                    "Inactive interview templates cannot be edited."
            );
        }

        validateRequest(request);

        boolean duplicateName = templateRepository
                .findAllByCompanyId(companyId)
                .stream()
                .anyMatch(existing ->
                        !existing.getId().equals(templateId)
                                && existing.getName().equalsIgnoreCase(
                                request.name().trim()
                        )
                );

        if (duplicateName) {
            throw new BusinessException(
                    "Another interview template already uses this name."
            );
        }

        InterviewTemplateVersion previousVersion =
                versionRepository
                        .findTopByTemplate_IdOrderByVersionNumberDesc(
                                templateId
                        )
                        .orElseThrow(() -> new BusinessException(
                                "Previous template version was not found."
                        ));

        template.setName(request.name().trim());
        template.setDescription(request.description());

        templateRepository.save(template);

        int nextVersionNumber =
                previousVersion.getVersionNumber() + 1;

        InterviewTemplateVersion newVersion =
                createVersion(template, request, nextVersionNumber);

        auditService.logAction(
                "UPDATE",
                "InterviewTemplate",
                template.getId(),
                "Updated interview template: " + template.getName()
                        + " to version " + nextVersionNumber,
                authService.getCurrentCompanyRef()
        );

        return buildResponse(template, newVersion);
    }

    // -------------------------------------------------------
    // DEACTIVATE TEMPLATE
    // -------------------------------------------------------

    public void deactivateTemplate(Long templateId) {

        Long companyId = authService.getCurrentCompanyId();

        InterviewTemplate template =
                findTemplate(templateId, companyId);

        if (!Boolean.TRUE.equals(template.getActive())) {
            throw new BusinessException(
                    "This interview template is already inactive."
            );
        }

        template.setActive(false);
        templateRepository.save(template);

        auditService.logAction(
                "DEACTIVATE",
                "InterviewTemplate",
                template.getId(),
                "Deactivated interview template: " + template.getName(),
                authService.getCurrentCompanyRef()
        );
    }

    // -------------------------------------------------------
    // ASSIGN INTERVIEW TEMPLATE TO A VACANCY
    // -------------------------------------------------------

    public VacancyInterviewTemplateResponseDTO assignTemplateToVacancy(
            Long vacancyId,
            VacancyInterviewTemplateRequestDTO request
    ) {

        if (request == null || request.templateId() == null) {
            throw new BusinessException(
                    "Interview template ID is required."
            );
        }

        Long companyId = authService.getCurrentCompanyId();
        String companyRef = authService.getCurrentCompanyRef();

        // Verify that the vacancy belongs to the authenticated company.
        JobVacancy vacancy = jobVacancyRepository
                .findByIdAndCompanyRef(vacancyId, companyRef)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "JobVacancy",
                        "id",
                        vacancyId
                ));

        // Verify that the selected template belongs to this company.
        InterviewTemplate template =
                findTemplate(request.templateId(), companyId);

        if (!Boolean.TRUE.equals(template.getActive())) {
            throw new BusinessException(
                    "Inactive interview templates cannot be assigned."
            );
        }

        // Always assign the latest available template version.
        InterviewTemplateVersion version = versionRepository
                .findTopByTemplate_IdOrderByVersionNumberDesc(
                        template.getId()
                )
                .orElseThrow(() -> new BusinessException(
                        "No version found for this interview template."
                ));

        // Reuse the existing assignment if this vacancy already has one.
        VacancyInterviewTemplate assignment =
                vacancyTemplateRepository
                        .findByCompanyIdAndVacancyId(companyId, vacancyId)
                        .orElseGet(VacancyInterviewTemplate::new);

        boolean isNewAssignment = assignment.getId() == null;

        assignment.setCompanyId(companyId);
        assignment.setVacancyId(vacancy.getId());
        assignment.setTemplateVersion(version);
        assignment.setAssignedAt(LocalDateTime.now());
        assignment.setAssignedBy(authService.getCurrentUserId());

        assignment = vacancyTemplateRepository.save(assignment);

        auditService.logAction(
                isNewAssignment ? "ASSIGN" : "REASSIGN",
                "VacancyInterviewTemplate",
                assignment.getId(),
                (isNewAssignment
                        ? "Assigned interview template "
                        : "Reassigned interview template ")
                        + template.getName()
                        + " version " + version.getVersionNumber()
                        + " to vacancy " + vacancy.getTitle(),
                companyRef
        );

        return buildAssignmentResponse(assignment);
    }

    // -------------------------------------------------------
    // GET ASSIGNED TEMPLATE FOR A VACANCY
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public VacancyInterviewTemplateResponseDTO getVacancyTemplate(
            Long vacancyId
    ) {

        Long companyId = authService.getCurrentCompanyId();
        String companyRef = authService.getCurrentCompanyRef();

        // First verify that the vacancy exists and belongs to this company.
        // A missing or foreign-company vacancy must still return 404.
        jobVacancyRepository
                .findByIdAndCompanyRef(vacancyId, companyRef)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "JobVacancy",
                        "id",
                        vacancyId
                ));

        // An existing vacancy may not have an assigned template.
        // Return null in that case so the controller can return HTTP 204.
        VacancyInterviewTemplate assignment = vacancyTemplateRepository
                .findByCompanyIdAndVacancyId(companyId, vacancyId)
                .orElse(null);

        if (assignment == null) {
            return null;
        }

        return buildAssignmentResponse(assignment);
    }

    // -------------------------------------------------------
    // BUILD VACANCY TEMPLATE ASSIGNMENT RESPONSE
    // -------------------------------------------------------

    private VacancyInterviewTemplateResponseDTO buildAssignmentResponse(
            VacancyInterviewTemplate assignment
    ) {

        InterviewTemplateVersion version =
                assignment.getTemplateVersion();

        InterviewTemplate template = version.getTemplate();

        return new VacancyInterviewTemplateResponseDTO(
                assignment.getId(),
                assignment.getVacancyId(),
                template.getId(),
                template.getName(),
                version.getId(),
                version.getVersionNumber(),
                assignment.getAssignedAt(),
                assignment.getAssignedBy()
        );
    }

    // -------------------------------------------------------
    // CREATE VERSION WITH ROUNDS AND CRITERIA
    // -------------------------------------------------------

    private InterviewTemplateVersion createVersion(
            InterviewTemplate template,
            InterviewTemplateRequestDTO request,
            int versionNumber
    ) {

        InterviewTemplateVersion version =
                new InterviewTemplateVersion();

        version.setTemplate(template);
        version.setVersionNumber(versionNumber);

        version = versionRepository.save(version);

        for (InterviewTemplateRequestDTO.RoundRequestDTO roundRequest
                : request.rounds()) {

            InterviewTemplateRound round =
                    new InterviewTemplateRound();

            round.setTemplateVersion(version);
            round.setRoundName(roundRequest.roundName().trim());
            round.setRoundOrder(roundRequest.roundOrder());
            round.setDurationMinutes(roundRequest.durationMinutes());

            round = roundRepository.save(round);

            for (InterviewTemplateRequestDTO.CriteriaRequestDTO criteriaRequest
                    : roundRequest.criteria()) {

                InterviewTemplateCriteria criteria =
                        new InterviewTemplateCriteria();

                criteria.setRound(round);
                criteria.setCriteriaKey(
                        criteriaRequest.criteriaKey().trim()
                );
                criteria.setCriteriaName(
                        criteriaRequest.criteriaName().trim()
                );
                criteria.setDescription(
                        criteriaRequest.description()
                );
                criteria.setRequired(
                        criteriaRequest.required()
                );
                criteria.setDisplayOrder(
                        criteriaRequest.displayOrder()
                );

                criteriaRepository.save(criteria);
            }
        }

        return version;
    }

    // -------------------------------------------------------
    // VALIDATE REQUEST
    // -------------------------------------------------------

    private void validateRequest(
            InterviewTemplateRequestDTO request
    ) {

        if (request == null) {
            throw new BusinessException(
                    "Interview template request is required."
            );
        }

        if (request.name() == null || request.name().isBlank()) {
            throw new BusinessException(
                    "Interview template name is required."
            );
        }

        if (request.rounds() == null || request.rounds().isEmpty()) {
            throw new BusinessException(
                    "At least one interview round is required."
            );
        }

        Set<Integer> roundOrders = new HashSet<>();

        for (InterviewTemplateRequestDTO.RoundRequestDTO round
                : request.rounds()) {

            if (round == null
                    || round.roundName() == null
                    || round.roundName().isBlank()) {
                throw new BusinessException(
                        "Every interview round must have a name."
                );
            }

            if (round.roundOrder() == null
                    || !roundOrders.add(round.roundOrder())) {
                throw new BusinessException(
                        "Interview round orders must be unique."
                );
            }

            if (round.criteria() == null || round.criteria().isEmpty()) {
                throw new BusinessException(
                        "Every interview round must have at least one criterion."
                );
            }

            Set<String> criteriaKeys = new HashSet<>();
            Set<Integer> displayOrders = new HashSet<>();

            for (InterviewTemplateRequestDTO.CriteriaRequestDTO criteria
                    : round.criteria()) {

                if (criteria == null
                        || criteria.criteriaKey() == null
                        || criteria.criteriaKey().isBlank()
                        || criteria.criteriaName() == null
                        || criteria.criteriaName().isBlank()) {
                    throw new BusinessException(
                            "Every interview criterion must have a key and name."
                    );
                }

                String key = criteria.criteriaKey()
                        .trim()
                        .toLowerCase(Locale.ROOT);

                if (!criteriaKeys.add(key)) {
                    throw new BusinessException(
                            "Duplicate criteria key in round: "
                                    + round.roundName()
                    );
                }

                if (criteria.displayOrder() == null
                        || !displayOrders.add(criteria.displayOrder())) {
                    throw new BusinessException(
                            "Criteria display orders must be unique in round: "
                                    + round.roundName()
                    );
                }
            }
        }
    }

    // -------------------------------------------------------
    // FIND TEMPLATE WITH COMPANY OWNERSHIP CHECK
    // -------------------------------------------------------

    private InterviewTemplate findTemplate(
            Long templateId,
            Long companyId
    ) {

        return templateRepository
                .findByIdAndCompanyId(templateId, companyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "InterviewTemplate",
                                "id",
                                templateId
                        )
                );
    }

    // -------------------------------------------------------
    // BUILD TEMPLATE RESPONSE DTO
    // -------------------------------------------------------

    private InterviewTemplateResponseDTO buildResponse(
            InterviewTemplate template,
            InterviewTemplateVersion version
    ) {

        List<InterviewTemplateResponseDTO.RoundResponseDTO> rounds =
                roundRepository
                        .findAllByTemplateVersion_IdOrderByRoundOrderAsc(
                                version.getId()
                        )
                        .stream()
                        .map(round -> {

                            List<InterviewTemplateResponseDTO.CriteriaResponseDTO>
                                    criteria =
                                    criteriaRepository
                                            .findAllByRound_IdOrderByDisplayOrderAsc(
                                                    round.getId()
                                            )
                                            .stream()
                                            .map(item ->
                                                    new InterviewTemplateResponseDTO
                                                            .CriteriaResponseDTO(
                                                            item.getId(),
                                                            item.getCriteriaKey(),
                                                            item.getCriteriaName(),
                                                            item.getDescription(),
                                                            item.getRequired(),
                                                            item.getDisplayOrder()
                                                    ))
                                            .toList();

                            return new InterviewTemplateResponseDTO
                                    .RoundResponseDTO(
                                    round.getId(),
                                    round.getRoundName(),
                                    round.getRoundOrder(),
                                    round.getDurationMinutes(),
                                    criteria
                            );
                        })
                        .toList();

        return new InterviewTemplateResponseDTO(
                template.getId(),
                template.getName(),
                template.getDescription(),
                template.getActive(),
                version.getId(),
                version.getVersionNumber(),
                version.getCreatedAt(),
                rounds
        );
    }
}
