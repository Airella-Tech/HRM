
package com.airella.hrm.service;

import com.airella.hrm.dto.InterviewDTO;
import com.airella.hrm.dto.InterviewRequestDTO;
import com.airella.hrm.dto.UserSummaryDTO;
import com.airella.hrm.exception.BusinessException;
import com.airella.hrm.exception.ResourceNotFoundException;
import com.airella.hrm.model.Interview;
import com.airella.hrm.model.InterviewEvaluatorAssignment;
import com.airella.hrm.model.InterviewRoundDecision;
import com.airella.hrm.model.InterviewTemplateRound;
import com.airella.hrm.model.InterviewTemplateVersion;
import com.airella.hrm.model.PhysicalLocation;
import com.airella.hrm.model.VacancyInterviewTemplate;
import com.airella.hrm.repository.InterviewEvaluatorAssignmentRepository;
import com.airella.hrm.repository.InterviewRepository;
import com.airella.hrm.repository.InterviewRoundDecisionRepository;
import com.airella.hrm.repository.InterviewTemplateRoundRepository;
import com.airella.hrm.repository.PhysicalLocationRepository;
import com.airella.hrm.repository.VacancyInterviewTemplateRepository;
import com.airella.hrm.dto.InterviewConflictCheckRequestDTO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class InterviewService {

    private static final Logger log =
            LoggerFactory.getLogger(InterviewService.class);

    // Original fixed rounds are retained for legacy interviews.
    private static final List<String> INTERVIEW_ROUNDS = List.of(
            "Technical Interview",
            "HR Interview",
            "Hiring Manager Interview",
            "Final Interview"
    );

    private final InterviewRepository interviewRepository;
    private final InterviewEvaluatorAssignmentRepository assignmentRepository;
    private final InterviewRoundDecisionRepository decisionRepository;
    private final PhysicalLocationRepository physicalLocationRepository;
    private final EmployeeDirectory employeeDirectory;
    private final AuthService authService;
    private final PermissionService permissionService;
    private final AuditService auditService;
    private final InterviewEmailService interviewEmailService;
    private final InterviewEvaluationService interviewEvaluationService;
    private final RecruitmentNotificationService notificationService;
    private final InterviewerLeaveValidationService interviewerLeaveValidationService;

    private final VacancyInterviewTemplateRepository vacancyTemplateRepository;
    private final InterviewTemplateRoundRepository templateRoundRepository;

    public InterviewService(
            InterviewRepository interviewRepository,
            InterviewEvaluatorAssignmentRepository assignmentRepository,
            InterviewRoundDecisionRepository decisionRepository,
            PhysicalLocationRepository physicalLocationRepository,
            EmployeeDirectory employeeDirectory,
            AuthService authService,
            PermissionService permissionService,
            AuditService auditService,
            InterviewEmailService interviewEmailService,
            InterviewEvaluationService interviewEvaluationService,
            RecruitmentNotificationService notificationService,
            InterviewerLeaveValidationService interviewerLeaveValidationService,
            VacancyInterviewTemplateRepository vacancyTemplateRepository,
            InterviewTemplateRoundRepository templateRoundRepository) {

        this.interviewRepository = interviewRepository;
        this.assignmentRepository = assignmentRepository;
        this.decisionRepository = decisionRepository;
        this.physicalLocationRepository = physicalLocationRepository;
        this.employeeDirectory = employeeDirectory;
        this.authService = authService;
        this.permissionService = permissionService;
        this.auditService = auditService;
        this.interviewEmailService = interviewEmailService;
        this.interviewEvaluationService = interviewEvaluationService;
        this.notificationService = notificationService;
        this.interviewerLeaveValidationService = interviewerLeaveValidationService;
        this.vacancyTemplateRepository = vacancyTemplateRepository;
        this.templateRoundRepository = templateRoundRepository;
    }

    // ------------------------------------------------------------
// VALIDATE INTERVIEW SCHEDULE WITHOUT SAVING
// ------------------------------------------------------------

    @Transactional(readOnly = true)
    public void validateSchedule(InterviewRequestDTO request) {

        Long companyId = authService.getCurrentCompanyId();

        Interview interview = new Interview();
        interview.setCompanyId(companyId);

        apply(interview, request, companyId);

        InterviewTemplateVersion templateVersion =
                getAssignedTemplateVersion(
                        interview.getVacancyId(),
                        companyId
                );

        interview.setTemplateVersion(templateVersion);

        validateRoundProgression(interview, companyId);

        // Resolve interviewer IDs even when the request contains only a name.
        List<Long> resolvedInterviewerIds =
                getRequestedInterviewerIds(request);

        validateNoInterviewerConflicts(
                interview,
                resolvedInterviewerIds,
                companyId
        );

        validateNoInterviewerApprovedLeave(
                interview,
                resolvedInterviewerIds,
                companyId
        );

        validateNoCandidateConflicts(interview, companyId);

        validateNoPhysicalLocationConflicts(interview, companyId);
    }



    @Transactional(readOnly = true)
    public Map<String, Object> checkScheduleConflicts(
            InterviewConflictCheckRequestDTO request
    ) {
        if (request == null
                || request.interviewDate() == null
                || request.interviewTime() == null) {
            throw new BusinessException(
                    "Interview date and time are required."
            );
        }

        Integer duration = request.durationMinutes() == null
                ? 60
                : request.durationMinutes();

        if (duration < 1 || duration > 480) {
            throw new BusinessException(
                    "Interview duration must be between 1 and 480 minutes."
            );
        }

        String interviewerName = request.interviewerName() == null
                ? null
                : request.interviewerName().trim();

        boolean hasInterviewerName =
                interviewerName != null && !interviewerName.isBlank();

        boolean hasInterviewerIds =
                request.interviewerIds() != null
                        && !request.interviewerIds().isEmpty();

        if (!hasInterviewerName && !hasInterviewerIds) {
            throw new BusinessException(
                    "Please provide an interviewer name or interviewer ID."
            );
        }

        if (hasInterviewerName && hasInterviewerIds) {
            throw new BusinessException(
                    "Provide either an interviewer name or interviewer IDs, not both."
            );
        }

        Long companyId = authService.getCurrentCompanyId();

        // Resolve the interviewer using either their name or ID.
        List<UserSummaryDTO> selectedUsers;

        if (hasInterviewerName) {
            selectedUsers = resolveInterviewerByName(interviewerName);
        } else {
            selectedUsers = resolveInterviewerUsers(
                    request.interviewerIds()
            );
        }

        if (selectedUsers.isEmpty()) {
            throw new BusinessException(
                    "No valid interviewer was found."
            );
        }

        List<Long> resolvedInterviewerIds = selectedUsers.stream()
                .map(UserSummaryDTO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (resolvedInterviewerIds.isEmpty()) {
            throw new BusinessException(
                    "Unable to identify the selected interviewer."
            );
        }

        Interview proposedInterview = new Interview();
        proposedInterview.setCompanyId(companyId);
        proposedInterview.setInterviewDate(request.interviewDate());
        proposedInterview.setInterviewTime(request.interviewTime());
        proposedInterview.setDurationMinutes(duration);

        // Check existing interview bookings.
        validateNoInterviewerConflicts(
                proposedInterview,
                resolvedInterviewerIds,
                companyId
        );

        // Check approved interviewer leave.
        validateNoInterviewerApprovedLeave(
                proposedInterview,
                resolvedInterviewerIds,
                companyId
        );

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("available", true);
        result.put("interviewDate", request.interviewDate());
        result.put("interviewTime", request.interviewTime());
        result.put("durationMinutes", duration);
        result.put("interviewerIds", resolvedInterviewerIds);
        result.put(
                "interviewerNames",
                selectedUsers.stream()
                        .map(UserSummaryDTO::getFullName)
                        .toList()
        );
        result.put(
                "message",
                "No interviewer scheduling conflicts or approved leave found."
        );

        return result;
    }



    // ------------------------------------------------------------
    // CREATE INTERVIEW
    // ------------------------------------------------------------

    public InterviewDTO create(InterviewRequestDTO request) {

        Long companyId = authService.getCurrentCompanyId();

        Interview interview = new Interview();
        interview.setCompanyId(companyId);
        interview.setCreatedBy(permissionService.currentUserId());

        apply(interview, request, companyId);

        // Load the template version currently assigned to this vacancy.
        // The exact version is stored on the interview so later template
        // reassignment cannot affect an already scheduled interview.
        InterviewTemplateVersion templateVersion =
                getAssignedTemplateVersion(
                        interview.getVacancyId(),
                        companyId
                );

        interview.setTemplateVersion(templateVersion);

        validateRoundProgression(interview, companyId);

        List<Long> resolvedInterviewerIds =
                getRequestedInterviewerIds(request);

        validateNoInterviewerConflicts(
                interview,
                resolvedInterviewerIds,
                companyId
        );

        validateNoInterviewerApprovedLeave(
                interview,
                resolvedInterviewerIds,
                companyId
        );

        validateNoCandidateConflicts(interview, companyId);

        validateNoPhysicalLocationConflicts(interview, companyId);

        interview = interviewRepository.save(interview);

        syncAssignments(interview, request, companyId);

        notificationService.interviewScheduled(interview);

        audit(
                "INTERVIEW_CREATED",
                interview,
                "Created interview for " + interview.getCandidateName()
        );

        try {
            interviewEmailService.sendInvitation(interview, false);
            interview = interviewRepository.save(interview);

        } catch (Exception exception) {
            log.error(
                    "Failed to send interview invitation for interview ID {}: {}",
                    interview.getId(),
                    exception.getMessage(),
                    exception
            );

            interview.setInvitationStatus("Failed");
            interview = interviewRepository.save(interview);
        }

        return toDto(interview);
    }

    // ------------------------------------------------------------
    // UPDATE / RESCHEDULE INTERVIEW
    // ------------------------------------------------------------

    public InterviewDTO update(Long id, InterviewRequestDTO request) {

        Long companyId = authService.getCurrentCompanyId();
        Interview interview = find(id, companyId);

        if ("Completed".equalsIgnoreCase(interview.getStatus())
                || "Cancelled".equalsIgnoreCase(interview.getStatus())) {

            throw new BusinessException(
                    "Completed or cancelled interviews cannot be rescheduled."
            );
        }

        String originalRound = interview.getInterviewRound();

        // A template-based interview must remain linked to its original
        // vacancy and template version.
        if (interview.getTemplateVersion() != null
                && !Objects.equals(
                interview.getVacancyId(),
                request.vacancyId())) {

            throw new BusinessException(
                    "The vacancy of an interview using a configured template "
                            + "cannot be changed."
            );
        }

        Set<Long> oldAssignmentIds =
                assignmentRepository.findByCompanyIdAndInterviewId(
                                companyId,
                                interview.getId()
                        )
                        .stream()
                        .map(InterviewEvaluatorAssignment::getEmployeeId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());

        String oldCandidateName = interview.getCandidateName();
        String oldCandidateEmail = interview.getCandidateEmail();
        String oldVacancyTitle = interview.getVacancyTitle();
        String oldInterviewRound = interview.getInterviewRound();
        LocalDate oldInterviewDate = interview.getInterviewDate();
        var oldInterviewTime = interview.getInterviewTime();
        Integer oldDuration = interview.getDurationMinutes();
        String oldInterviewerName = interview.getInterviewerName();
        String oldInterviewType = interview.getInterviewType();
        String oldMeetingLink = interview.getMeetingLink();
        String oldLocation = interview.getLocation();

        Long oldPhysicalLocationId =
                interview.getPhysicalLocation() == null
                        ? null
                        : interview.getPhysicalLocation().getId();

        apply(interview, request, companyId);

        if (!Objects.equals(
                normalizeRound(originalRound),
                normalizeRound(interview.getInterviewRound()))) {

            throw new BusinessException(
                    "An existing interview's round cannot be changed. "
                            + "Create a separate interview for another round."
            );
        }

        // apply() does not change the stored templateVersion.
        // Therefore an existing interview continues using its original version.
        validateRoundProgression(interview, companyId);

        List<Long> interviewerIdsToCheck;

        if (request.interviewerIds() != null
                && !request.interviewerIds().isEmpty()) {

            interviewerIdsToCheck =
                    getRequestedInterviewerIds(request);

        } else if (blankToNull(request.interviewerName()) != null) {

            interviewerIdsToCheck =
                    getRequestedInterviewerIds(request);

        } else if (request.interviewerIds() != null) {

            // An explicitly supplied empty list means clear assignments.
            interviewerIdsToCheck = List.of();

        } else {

            // Neither IDs nor a name were supplied.
            // Preserve the existing assignments for validation.
            interviewerIdsToCheck =
                    assignmentRepository.findByCompanyIdAndInterviewId(
                                    companyId,
                                    interview.getId()
                            )
                            .stream()
                            .map(InterviewEvaluatorAssignment::getEmployeeId)
                            .filter(Objects::nonNull)
                            .distinct()
                            .toList();
        }

        validateNoInterviewerConflicts(
                interview,
                interviewerIdsToCheck,
                companyId
        );

        validateNoInterviewerApprovedLeave(
                interview,
                interviewerIdsToCheck,
                companyId
        );

        validateNoCandidateConflicts(interview, companyId);

        validateNoPhysicalLocationConflicts(interview, companyId);

        Long newPhysicalLocationId =
                interview.getPhysicalLocation() == null
                        ? null
                        : interview.getPhysicalLocation().getId();

        boolean physicalLocationChanged =
                !Objects.equals(
                        oldPhysicalLocationId,
                        newPhysicalLocationId
                );

        boolean invitationDetailsChanged =
                !Objects.equals(oldCandidateName, interview.getCandidateName())
                        || !Objects.equals(oldCandidateEmail, interview.getCandidateEmail())
                        || !Objects.equals(oldVacancyTitle, interview.getVacancyTitle())
                        || !Objects.equals(oldInterviewRound, interview.getInterviewRound())
                        || !Objects.equals(oldInterviewDate, interview.getInterviewDate())
                        || !Objects.equals(oldInterviewTime, interview.getInterviewTime())
                        || !Objects.equals(oldDuration, interview.getDurationMinutes())
                        || !Objects.equals(oldInterviewerName, interview.getInterviewerName())
                        || !Objects.equals(oldInterviewType, interview.getInterviewType())
                        || !Objects.equals(oldMeetingLink, interview.getMeetingLink())
                        || !Objects.equals(oldLocation, interview.getLocation())
                        || physicalLocationChanged;

        interview = interviewRepository.save(interview);

        syncAssignments(interview, request, companyId);

        Set<Long> newAssignmentIds =
                assignmentRepository.findByCompanyIdAndInterviewId(
                                companyId,
                                interview.getId()
                        )
                        .stream()
                        .map(InterviewEvaluatorAssignment::getEmployeeId)
                        .filter(Objects::nonNull)
                        .filter(employeeId -> !oldAssignmentIds.contains(employeeId))
                        .collect(Collectors.toCollection(LinkedHashSet::new));

        if (invitationDetailsChanged) {

            notificationService.interviewRescheduled(interview);

        } else if (!newAssignmentIds.isEmpty()) {

            notificationService.interviewerAssigned(
                    interview,
                    newAssignmentIds
            );
        }

        audit(
                "INTERVIEW_UPDATED",
                interview,
                "Updated interview for " + interview.getCandidateName()
        );

        if (invitationDetailsChanged) {

            try {
                interviewEmailService.sendInvitation(interview, true);
                interview = interviewRepository.save(interview);

            } catch (Exception exception) {
                log.error(
                        "Failed to resend interview invitation for interview ID {}: {}",
                        interview.getId(),
                        exception.getMessage(),
                        exception
                );

                interview.setInvitationStatus("Failed");
                interview = interviewRepository.save(interview);
            }
        }

        return toDto(interview);
    }

    // ------------------------------------------------------------
    // LOAD TEMPLATE VERSION ASSIGNED TO A VACANCY
    // ------------------------------------------------------------

    private InterviewTemplateVersion getAssignedTemplateVersion(
            Long vacancyId,
            Long companyId) {

        if (vacancyId == null) {
            throw new BusinessException(
                    "A vacancy is required to schedule an interview. "
                            + "Please select a vacancy."
            );
        }

        VacancyInterviewTemplate assignment =
                vacancyTemplateRepository
                        .findByCompanyIdAndVacancyId(companyId, vacancyId)
                        .orElseThrow(() ->
                                new BusinessException(
                                        "No interview template has been assigned "
                                                + "to this vacancy. Please ask the "
                                                + "Recruitment Manager to assign "
                                                + "an interview template before "
                                                + "scheduling interviews."
                                )
                        );

        InterviewTemplateVersion templateVersion =
                assignment.getTemplateVersion();

        if (templateVersion == null) {
            throw new BusinessException(
                    "The assigned interview template does not have a valid version. "
                            + "Please contact the Recruitment Manager."
            );
        }

        return templateVersion;
    }

    // ------------------------------------------------------------
    // VALIDATE INTERVIEW ROUND PROGRESSION
    // ------------------------------------------------------------

    private void validateRoundProgression(
            Interview interview,
            Long companyId) {

        if (interview.getTemplateVersion() != null) {

            validateTemplateRoundProgression(interview, companyId);

        } else {

            // Legacy interviews continue using the original fixed rounds.
            validateLegacyRoundProgression(interview, companyId);
        }
    }

    // ------------------------------------------------------------
    // CONFIGURABLE TEMPLATE ROUND PROGRESSION
    // ------------------------------------------------------------

    private void validateTemplateRoundProgression(
            Interview interview,
            Long companyId) {

        InterviewTemplateVersion templateVersion =
                interview.getTemplateVersion();

        List<InterviewTemplateRound> configuredRounds =
                templateRoundRepository
                        .findAllByTemplateVersion_IdOrderByRoundOrderAsc(
                                templateVersion.getId()
                        );

        if (configuredRounds == null || configuredRounds.isEmpty()) {
            throw new BusinessException(
                    "The assigned interview template has no configured rounds. "
                            + "Please contact the Recruitment Manager."
            );
        }

        String currentRoundName =
                normalizeRound(interview.getInterviewRound());

        int currentIndex = -1;

        for (int i = 0; i < configuredRounds.size(); i++) {

            if (Objects.equals(
                    normalizeRound(configuredRounds.get(i).getRoundName()),
                    currentRoundName)) {

                currentIndex = i;
                break;
            }
        }

        if (currentIndex == -1) {
            throw new BusinessException(
                    "The interview round '" + interview.getInterviewRound()
                            + "' is not part of the assigned interview template."
            );
        }

        InterviewTemplateRound currentConfiguredRound =
                configuredRounds.get(currentIndex);

        // The template controls the interview duration.
        Integer configuredDuration =
                currentConfiguredRound.getDurationMinutes();

        if (configuredDuration == null
                || configuredDuration <= 0
                || configuredDuration > 480) {

            throw new BusinessException(
                    "The configured duration for "
                            + currentConfiguredRound.getRoundName()
                            + " is invalid. Please contact the Recruitment Manager."
            );
        }

        interview.setDurationMinutes(configuredDuration);

        // The first configured round does not require a previous round.
        if (currentIndex == 0) {
            return;
        }

        if (interview.getApplicationId() == null) {
            throw new BusinessException(
                    "An application ID is required to validate interview progression."
            );
        }

        if (interview.getVacancyId() == null) {
            throw new BusinessException(
                    "A vacancy ID is required to validate interview progression."
            );
        }

        InterviewTemplateRound previousConfiguredRound =
                configuredRounds.get(currentIndex - 1);

        String previousRoundName =
                previousConfiguredRound.getRoundName();

        List<Interview> applicationInterviews =
                interviewRepository
                        .findByCompanyIdAndApplicationIdAndVacancyIdOrderByInterviewDateAscInterviewTimeAsc(
                                companyId,
                                interview.getApplicationId(),
                                interview.getVacancyId()
                        );

        Long currentTemplateVersionId = templateVersion.getId();

        List<Interview> previousRoundInterviews =
                applicationInterviews.stream()
                        .filter(existing ->
                                existing.getId() == null
                                        || !existing.getId().equals(interview.getId()))
                        .filter(existing ->
                                !"Cancelled".equalsIgnoreCase(existing.getStatus()))
                        .filter(existing ->
                                existing.getTemplateVersion() != null
                                        && Objects.equals(
                                        existing.getTemplateVersion().getId(),
                                        currentTemplateVersionId
                                ))
                        .filter(existing ->
                                Objects.equals(
                                        normalizeRound(existing.getInterviewRound()),
                                        normalizeRound(previousRoundName)
                                ))
                        .toList();

        if (previousRoundInterviews.isEmpty()) {
            throw new BusinessException(
                    "The candidate must have a "
                            + previousRoundName
                            + " interview before the "
                            + currentConfiguredRound.getRoundName()
                            + " can be scheduled."
            );
        }

        boolean previousRoundApproved =
                previousRoundInterviews.stream()
                        .anyMatch(previousInterview -> {

                            if (!"Completed".equalsIgnoreCase(
                                    previousInterview.getStatus())) {
                                return false;
                            }

                            boolean allEvaluationsSubmitted =
                                    interviewEvaluationService
                                            .hasAllAssignedEvaluationsSubmitted(
                                                    previousInterview.getId()
                                            );

                            if (!allEvaluationsSubmitted) {
                                return false;
                            }

                            return decisionRepository
                                    .existsByCompanyIdAndInterviewIdAndDecision(
                                            companyId,
                                            previousInterview.getId(),
                                            InterviewRoundDecision.Decision.APPROVED
                                    );
                        });

        if (!previousRoundApproved) {
            throw new BusinessException(
                    "The candidate cannot proceed to "
                            + currentConfiguredRound.getRoundName()
                            + ". The "
                            + previousRoundName
                            + " must be completed, every assigned interviewer "
                            + "must submit an evaluation, and the "
                            + "Recruitment Manager must approve the round."
            );
        }
    }

    // ------------------------------------------------------------
    // LEGACY FIXED ROUND PROGRESSION
    // ------------------------------------------------------------

    private void validateLegacyRoundProgression(
            Interview interview,
            Long companyId) {

        String round = interview.getInterviewRound();
        int currentIndex = getRoundIndex(round);

        if (currentIndex == -1) {
            throw new BusinessException(
                    "Invalid interview round. Choose Technical Interview, "
                            + "HR Interview, Hiring Manager Interview, or Final Interview."
            );
        }

        if (currentIndex == 0) {
            return;
        }

        if (interview.getApplicationId() == null) {
            throw new BusinessException(
                    "An application ID is required to validate interview progression."
            );
        }

        if (interview.getVacancyId() == null) {
            throw new BusinessException(
                    "A vacancy ID is required to validate interview progression."
            );
        }

        List<Interview> applicationInterviews =
                interviewRepository
                        .findByCompanyIdAndApplicationIdAndVacancyIdOrderByInterviewDateAscInterviewTimeAsc(
                                companyId,
                                interview.getApplicationId(),
                                interview.getVacancyId()
                        );

        String previousRound = INTERVIEW_ROUNDS.get(currentIndex - 1);

        List<Interview> previousRoundInterviews =
                applicationInterviews.stream()
                        .filter(existing ->
                                existing.getId() == null
                                        || !existing.getId().equals(interview.getId()))
                        .filter(existing ->
                                !"Cancelled".equalsIgnoreCase(existing.getStatus()))
                        .filter(existing ->
                                getRoundIndex(existing.getInterviewRound())
                                        == currentIndex - 1)
                        .toList();

        if (previousRoundInterviews.isEmpty()) {
            throw new BusinessException(
                    "The candidate must have a " + previousRound
                            + " interview before the " + round
                            + " can be scheduled."
            );
        }

        boolean previousRoundApproved =
                previousRoundInterviews.stream()
                        .anyMatch(previousInterview -> {

                            if (!"Completed".equalsIgnoreCase(
                                    previousInterview.getStatus())) {
                                return false;
                            }

                            boolean allEvaluationsSubmitted =
                                    interviewEvaluationService
                                            .hasAllAssignedEvaluationsSubmitted(
                                                    previousInterview.getId()
                                            );

                            if (!allEvaluationsSubmitted) {
                                return false;
                            }

                            return decisionRepository
                                    .existsByCompanyIdAndInterviewIdAndDecision(
                                            companyId,
                                            previousInterview.getId(),
                                            InterviewRoundDecision.Decision.APPROVED
                                    );
                        });

        if (!previousRoundApproved) {
            throw new BusinessException(
                    "The candidate cannot proceed to " + round
                            + ". The " + previousRound
                            + " must be completed, every assigned interviewer "
                            + "must submit an evaluation, and the "
                            + "Recruitment Manager must approve the round."
            );
        }
    }

    private int getRoundIndex(String round) {

        if (round == null || round.isBlank()) {
            return -1;
        }

        String normalized = normalizeRound(round);

        return switch (normalized) {
            case "technical", "technical interview" -> 0;
            case "hr", "hr interview" -> 1;
            case "hiring manager", "hiring manager interview" -> 2;
            case "final", "final interview" -> 3;
            default -> -1;
        };
    }

    private String normalizeRound(String round) {

        if (round == null) {
            return null;
        }

        return round.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------
    // VALIDATE PHYSICAL LOCATION AVAILABILITY
    // ------------------------------------------------------------

    private void validateNoPhysicalLocationConflicts(
            Interview interview,
            Long companyId) {

        if (!"Physical".equalsIgnoreCase(interview.getInterviewType())) {
            return;
        }

        PhysicalLocation physicalLocation = interview.getPhysicalLocation();

        if (physicalLocation == null) {
            throw new BusinessException(
                    "Please select a physical interview location."
            );
        }

        int duration = interview.getDurationMinutes() == null
                ? 60
                : interview.getDurationMinutes();

        LocalDateTime newStart = LocalDateTime.of(
                interview.getInterviewDate(),
                interview.getInterviewTime()
        );

        LocalDateTime newEnd = newStart.plusMinutes(duration);

        LocalDate startDate = newStart.toLocalDate().minusDays(1);
        LocalDate endDate = newEnd.toLocalDate().plusDays(1);

        List<Interview> existingInterviews =
                interviewRepository
                        .findByCompanyIdAndPhysicalLocation_IdAndInterviewDateBetweenOrderByInterviewDateAscInterviewTimeAsc(
                                companyId,
                                physicalLocation.getId(),
                                startDate,
                                endDate
                        );

        for (Interview existing : existingInterviews) {

            if (interview.getId() != null
                    && interview.getId().equals(existing.getId())) {
                continue;
            }

            if ("Cancelled".equalsIgnoreCase(existing.getStatus())) {
                continue;
            }

            if (existing.getInterviewDate() == null
                    || existing.getInterviewTime() == null) {
                continue;
            }

            int existingDuration = existing.getDurationMinutes() == null
                    ? 60
                    : existing.getDurationMinutes();

            LocalDateTime existingStart = LocalDateTime.of(
                    existing.getInterviewDate(),
                    existing.getInterviewTime()
            );

            LocalDateTime existingEnd =
                    existingStart.plusMinutes(existingDuration);

            boolean overlaps =
                    newStart.isBefore(existingEnd)
                            && newEnd.isAfter(existingStart);

            if (overlaps) {

                throw new BusinessException(
                        "Room booking conflict! "
                                + physicalLocation.getName()
                                + " already has an interview scheduled from "
                                + existingStart
                                + " to "
                                + existingEnd
                                + ". Please select another room or time."
                );
            }
        }
    }

    // ------------------------------------------------------------
    // UPDATE INTERVIEW STATUS
    // ------------------------------------------------------------

    public InterviewDTO updateStatus(Long id, String requestedStatus) {

        Long companyId = authService.getCurrentCompanyId();
        Interview interview = find(id, companyId);

        if (requestedStatus == null || requestedStatus.isBlank()) {
            throw new BusinessException("Interview status is required.");
        }

        String newStatus;

        switch (requestedStatus.trim().toLowerCase(Locale.ROOT)) {

            case "scheduled" -> newStatus = "Scheduled";
            case "pending" -> newStatus = "Pending";
            case "in_progress", "in progress" -> newStatus = "In Progress";
            case "completed" -> newStatus = "Completed";
            case "cancelled", "canceled" -> newStatus = "Cancelled";

            default -> throw new BusinessException(
                    "Invalid interview status. Choose Scheduled, Pending, "
                            + "In Progress, Completed, or Cancelled."
            );
        }

        String currentStatus = interview.getStatus();

        if (currentStatus != null
                && (currentStatus.equalsIgnoreCase("Completed")
                || currentStatus.equalsIgnoreCase("Cancelled"))
                && !currentStatus.equalsIgnoreCase(newStatus)) {

            throw new BusinessException(
                    "A completed or cancelled interview cannot be reopened "
                            + "or changed to another status."
            );
        }

        if ("Completed".equalsIgnoreCase(newStatus)) {

            if (interview.getInterviewDate() == null
                    || interview.getInterviewTime() == null) {

                throw new BusinessException(
                        "Interview date and time must be available before completion."
                );
            }

            LocalDateTime scheduledDateTime = LocalDateTime.of(
                    interview.getInterviewDate(),
                    interview.getInterviewTime()
            );

            if (LocalDateTime.now().isBefore(scheduledDateTime)) {

                throw new BusinessException(
                        "An interview cannot be marked as completed before its scheduled date and time."
                );
            }

            if (assignmentRepository
                    .findByCompanyIdAndInterviewId(companyId, interview.getId())
                    .isEmpty()) {

                throw new BusinessException(
                        "Assign at least one interviewer before marking the interview as completed."
                );
            }
        }

        if (!Objects.equals(currentStatus, newStatus)) {

            interview.setStatus(newStatus);
            interview = interviewRepository.save(interview);

            audit(
                    "INTERVIEW_STATUS_UPDATED",
                    interview,
                    "Interview status changed from "
                            + (currentStatus == null ? "Unknown" : currentStatus)
                            + " to " + newStatus
            );

            notificationService.interviewStatusUpdated(
                    interview,
                    currentStatus == null ? "Unknown" : currentStatus
            );

            if ("Cancelled".equalsIgnoreCase(newStatus)) {

                try {
                    interviewEmailService.sendCancellationNotification(interview);

                } catch (Exception exception) {
                    log.error(
                            "Failed to process cancellation emails for interview ID {}: {}",
                            interview.getId(),
                            exception.getMessage(),
                            exception
                    );
                }
            }
        }

        return toDto(interview);
    }

    // ------------------------------------------------------------
    // ASSIGN / REPLACE INTERVIEWERS
    // ------------------------------------------------------------

    public InterviewDTO assignInterviewers(
            Long id,
            List<Long> employeeIds) {

        Long companyId = authService.getCurrentCompanyId();
        Interview interview = find(id, companyId);

        if ("Cancelled".equalsIgnoreCase(interview.getStatus())) {
            throw new BusinessException(
                    "Interviewers cannot be reassigned to cancelled interviews."
            );
        }

        if ("Completed".equalsIgnoreCase(interview.getStatus())
                && decisionRepository
                .findByCompanyIdAndInterviewId(companyId, interview.getId())
                .isPresent()) {

            throw new BusinessException(
                    "Interviewers cannot be changed after a manager decision has been recorded."
            );
        }

        if (employeeIds == null) {
            throw new BusinessException("Employee IDs are required.");
        }

        if ("Completed".equalsIgnoreCase(interview.getStatus())
                && employeeIds.isEmpty()) {

            throw new BusinessException(
                    "A completed interview must keep at least one interviewer."
            );
        }

        List<UserSummaryDTO> selectedUsers =
                resolveInterviewerUsers(employeeIds);

        validateNoInterviewerConflicts(
                interview,
                employeeIds,
                companyId
        );

        validateNoInterviewerApprovedLeave(
                interview,
                employeeIds,
                companyId
        );

        Set<Long> existingIds =
                assignmentRepository.findByCompanyIdAndInterviewId(
                                companyId,
                                interview.getId()
                        )
                        .stream()
                        .map(InterviewEvaluatorAssignment::getEmployeeId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());

        Set<Long> newlyAssignedIds = selectedUsers.stream()
                .map(UserSummaryDTO::getId)
                .filter(Objects::nonNull)
                .filter(employeeId -> !existingIds.contains(employeeId))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        syncAssignmentUsers(interview, selectedUsers, companyId);

        String interviewerNames = selectedUsers.stream()
                .map(UserSummaryDTO::getFullName)
                .filter(name -> name != null && !name.isBlank())
                .collect(Collectors.joining(", "));

        interview.setInterviewerName(blankToNull(interviewerNames));
        interview = interviewRepository.save(interview);

        if (!newlyAssignedIds.isEmpty()) {
            notificationService.interviewerAssigned(
                    interview,
                    newlyAssignedIds
            );
        }

        audit(
                "INTERVIEW_INTERVIEWERS_ASSIGNED",
                interview,
                "Updated interviewer assignments for "
                        + interview.getCandidateName()
        );

        return toDto(interview);
    }

    // ------------------------------------------------------------
    // VALIDATE INTERVIEWER APPROVED LEAVE
    // ------------------------------------------------------------

    private void validateNoInterviewerApprovedLeave(
            Interview interview,
            List<Long> interviewerIds,
            Long companyId) {

        if (interview.getInterviewDate() == null
                || interviewerIds == null
                || interviewerIds.isEmpty()) {
            return;
        }

        List<Long> validInterviewerIds = interviewerIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (validInterviewerIds.isEmpty()) {
            return;
        }

        interviewerLeaveValidationService.validateNoApprovedLeave(
                validInterviewerIds,
                companyId,
                interview.getInterviewDate()
        );
    }

    // ------------------------------------------------------------
    // VALIDATE INTERVIEWER SCHEDULING CONFLICTS
    // ------------------------------------------------------------

    private void validateNoInterviewerConflicts(
            Interview interview,
            List<Long> requestedInterviewerIds,
            Long companyId) {

        if (requestedInterviewerIds == null
                || requestedInterviewerIds.isEmpty()) {
            return;
        }

        if (interview.getInterviewDate() == null
                || interview.getInterviewTime() == null) {
            return;
        }

        List<UserSummaryDTO> selectedUsers =
                resolveInterviewerUsers(requestedInterviewerIds);

        Set<Long> selectedInterviewerIds = selectedUsers.stream()
                .map(UserSummaryDTO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (selectedInterviewerIds.isEmpty()) {
            return;
        }

        int newDuration = interview.getDurationMinutes() == null
                ? 60
                : interview.getDurationMinutes();

        LocalDateTime newStart = LocalDateTime.of(
                interview.getInterviewDate(),
                interview.getInterviewTime()
        );

        LocalDateTime newEnd = newStart.plusMinutes(newDuration);

        LocalDate startDate = newStart.toLocalDate().minusDays(1);
        LocalDate endDate = newEnd.toLocalDate().plusDays(1);

        List<Interview> existingInterviews =
                interviewRepository
                        .findByCompanyIdAndInterviewDateBetweenOrderByInterviewDateAscInterviewTimeAsc(
                                companyId,
                                startDate,
                                endDate
                        );

        List<Interview> relevantInterviews = existingInterviews.stream()
                .filter(existing -> interview.getId() == null
                        || !interview.getId().equals(existing.getId()))
                .filter(existing ->
                        !"Cancelled".equalsIgnoreCase(existing.getStatus()))
                .filter(existing -> existing.getInterviewDate() != null
                        && existing.getInterviewTime() != null)
                .toList();

        if (relevantInterviews.isEmpty()) {
            return;
        }

        List<Long> existingInterviewIds = relevantInterviews.stream()
                .map(Interview::getId)
                .filter(Objects::nonNull)
                .toList();

        if (existingInterviewIds.isEmpty()) {
            return;
        }

        Map<Long, Set<Long>> assignmentsByInterview =
                assignmentRepository
                        .findByCompanyIdAndInterviewIdIn(
                                companyId,
                                existingInterviewIds
                        )
                        .stream()
                        .filter(assignment ->
                                assignment.getInterviewId() != null
                                        && assignment.getEmployeeId() != null)
                        .collect(Collectors.groupingBy(
                                InterviewEvaluatorAssignment::getInterviewId,
                                Collectors.mapping(
                                        InterviewEvaluatorAssignment::getEmployeeId,
                                        Collectors.toSet()
                                )
                        ));

        for (Interview existing : relevantInterviews) {

            Set<Long> commonInterviewerIds = new HashSet<>(
                    assignmentsByInterview.getOrDefault(
                            existing.getId(),
                            Set.of()
                    )
            );

            commonInterviewerIds.retainAll(selectedInterviewerIds);

            if (commonInterviewerIds.isEmpty()) {
                continue;
            }

            int existingDuration = existing.getDurationMinutes() == null
                    ? 60
                    : existing.getDurationMinutes();

            LocalDateTime existingStart = LocalDateTime.of(
                    existing.getInterviewDate(),
                    existing.getInterviewTime()
            );

            LocalDateTime existingEnd =
                    existingStart.plusMinutes(existingDuration);

            boolean overlaps = newStart.isBefore(existingEnd)
                    && newEnd.isAfter(existingStart);

            if (overlaps) {

                String interviewerNames = selectedUsers.stream()
                        .filter(user ->
                                commonInterviewerIds.contains(user.getId()))
                        .map(UserSummaryDTO::getFullName)
                        .filter(name -> name != null && !name.isBlank())
                        .collect(Collectors.joining(", "));

                throw new BusinessException(
                        "Scheduling conflict! "
                                + interviewerNames
                                + " already have another interview scheduled from "
                                + existingStart
                                + " to "
                                + existingEnd
                                + ". Please select another time or interviewer."
                );
            }
        }
    }

    // ------------------------------------------------------------
    // VALIDATE CANDIDATE SCHEDULING CONFLICTS
    // ------------------------------------------------------------

    private void validateNoCandidateConflicts(
            Interview interview,
            Long companyId) {

        if (interview.getInterviewDate() == null
                || interview.getInterviewTime() == null) {
            return;
        }

        LocalDateTime newStart = LocalDateTime.of(
                interview.getInterviewDate(),
                interview.getInterviewTime()
        );

        int newDuration = interview.getDurationMinutes() == null
                ? 60
                : interview.getDurationMinutes();

        LocalDateTime newEnd = newStart.plusMinutes(newDuration);

        LocalDate startDate = newStart.toLocalDate().minusDays(1);
        LocalDate endDate = newEnd.toLocalDate().plusDays(1);

        List<Interview> existingInterviews =
                interviewRepository
                        .findByCompanyIdAndInterviewDateBetweenOrderByInterviewDateAscInterviewTimeAsc(
                                companyId,
                                startDate,
                                endDate
                        );

        for (Interview existing : existingInterviews) {

            if (interview.getId() != null
                    && interview.getId().equals(existing.getId())) {
                continue;
            }

            if ("Cancelled".equalsIgnoreCase(existing.getStatus())) {
                continue;
            }

            if (existing.getInterviewDate() == null
                    || existing.getInterviewTime() == null) {
                continue;
            }

            boolean sameApplication =
                    interview.getApplicationId() != null
                            && existing.getApplicationId() != null
                            && interview.getApplicationId()
                            .equals(existing.getApplicationId());

            boolean sameCandidateByEmail =
                    interview.getCandidateEmail() != null
                            && existing.getCandidateEmail() != null
                            && interview.getCandidateEmail().trim()
                            .equalsIgnoreCase(existing.getCandidateEmail().trim());

            if (!sameApplication && !sameCandidateByEmail) {
                continue;
            }

            int existingDuration = existing.getDurationMinutes() == null
                    ? 60
                    : existing.getDurationMinutes();

            LocalDateTime existingStart = LocalDateTime.of(
                    existing.getInterviewDate(),
                    existing.getInterviewTime()
            );

            LocalDateTime existingEnd =
                    existingStart.plusMinutes(existingDuration);

            boolean overlaps = newStart.isBefore(existingEnd)
                    && newEnd.isAfter(existingStart);

            if (overlaps) {
                throw new BusinessException(
                        "Candidate scheduling conflict! "
                                + interview.getCandidateName()
                                + " already has another interview scheduled from "
                                + existingStart
                                + " to "
                                + existingEnd
                                + ". Please select another date or time."
                );
            }
        }
    }

    // ------------------------------------------------------------
// CHECK APPLICATION INTERVIEW ROUND PROGRESSION
// ------------------------------------------------------------

    @Transactional(readOnly = true)
    public Map<String, Object> checkProgression(Long applicationId) {

        if (applicationId == null || applicationId <= 0) {
            throw new BusinessException("A valid application ID is required.");
        }

        Long companyId = authService.getCurrentCompanyId();

        // Get all interviews for this application within the company.
        List<Interview> applicationInterviews =
                interviewRepository
                        .findByCompanyIdAndApplicationIdOrderByInterviewDateDesc(
                                companyId,
                                applicationId
                        );

        // Cancelled interviews must not count towards progression.
        List<Interview> activeInterviews = applicationInterviews.stream()
                .filter(interview ->
                        !"Cancelled".equalsIgnoreCase(interview.getStatus()))
                .toList();

        if (activeInterviews.isEmpty()) {
            throw new ResourceNotFoundException(
                    "Interview",
                    "applicationId",
                    applicationId
            );
        }

        // Use the latest active interview to identify the vacancy
        // and the exact template version used by this application.
        Interview referenceInterview = activeInterviews.get(0);

        InterviewTemplateVersion templateVersion =
                referenceInterview.getTemplateVersion();

        // --------------------------------------------------------
        // TEMPLATE-BASED INTERVIEW PROGRESSION
        // --------------------------------------------------------

        if (templateVersion != null) {

            List<InterviewTemplateRound> configuredRounds =
                    templateRoundRepository
                            .findAllByTemplateVersion_IdOrderByRoundOrderAsc(
                                    templateVersion.getId()
                            );

            if (configuredRounds == null || configuredRounds.isEmpty()) {
                throw new BusinessException(
                        "The assigned interview template has no configured rounds."
                );
            }

            for (int i = 0; i < configuredRounds.size(); i++) {

                InterviewTemplateRound configuredRound =
                        configuredRounds.get(i);

                String roundName = configuredRound.getRoundName();

                // Find interviews for this exact round and template version.
                List<Interview> roundInterviews = activeInterviews.stream()
                        .filter(interview ->
                                Objects.equals(
                                        interview.getVacancyId(),
                                        referenceInterview.getVacancyId()
                                ))
                        .filter(interview ->
                                interview.getTemplateVersion() != null
                                        && Objects.equals(
                                        interview.getTemplateVersion().getId(),
                                        templateVersion.getId()
                                ))
                        .filter(interview ->
                                Objects.equals(
                                        normalizeRound(interview.getInterviewRound()),
                                        normalizeRound(roundName)
                                ))
                        .toList();

                // No interview exists for this round.
                // All preceding rounds have already passed the checks.
                if (roundInterviews.isEmpty()) {

                    String previousRound = i == 0
                            ? null
                            : configuredRounds.get(i - 1).getRoundName();

                    return buildProgressionResult(
                            applicationId,
                            referenceInterview,
                            previousRound,
                            roundName,
                            true,
                            i == 0
                                    ? "The candidate is eligible for the first interview round."
                                    : "The previous round was approved. The candidate can proceed to "
                                    + roundName + "."
                    );
                }

                // Check whether at least one interview in this round
                // satisfies all progression requirements.
                boolean roundApproved = roundInterviews.stream()
                        .anyMatch(interview -> {

                            if (!"Completed".equalsIgnoreCase(
                                    interview.getStatus())) {
                                return false;
                            }

                            boolean evaluationsSubmitted =
                                    interviewEvaluationService
                                            .hasAllAssignedEvaluationsSubmitted(
                                                    interview.getId()
                                            );

                            if (!evaluationsSubmitted) {
                                return false;
                            }

                            return decisionRepository
                                    .existsByCompanyIdAndInterviewIdAndDecision(
                                            companyId,
                                            interview.getId(),
                                            InterviewRoundDecision.Decision.APPROVED
                                    );
                        });

                if (!roundApproved) {

                    String followingRound =
                            i + 1 < configuredRounds.size()
                                    ? configuredRounds.get(i + 1).getRoundName()
                                    : null;

                    return buildProgressionResult(
                            applicationId,
                            referenceInterview,
                            roundName,
                            followingRound,
                            false,
                            "The " + roundName
                                    + " must be completed, all assigned interviewers "
                                    + "must submit their evaluations, and the "
                                    + "Recruitment Manager must approve the round "
                                    + "before the candidate can proceed."
                    );
                }
            }

            // Every configured round has been approved.
            return buildProgressionResult(
                    applicationId,
                    referenceInterview,
                    configuredRounds.get(configuredRounds.size() - 1).getRoundName(),
                    null,
                    false,
                    "The candidate has completed all configured interview rounds. "
                            + "There are no further rounds to schedule."
            );
        }

        // --------------------------------------------------------
        // LEGACY FIXED INTERVIEW PROGRESSION
        // --------------------------------------------------------

        for (int i = 0; i < INTERVIEW_ROUNDS.size(); i++) {

            final int roundIndex = i;

            String roundName = INTERVIEW_ROUNDS.get(roundIndex);

            List<Interview> roundInterviews = activeInterviews.stream()
                    .filter(interview ->
                            Objects.equals(
                                    interview.getVacancyId(),
                                    referenceInterview.getVacancyId()
                            ))
                    .filter(interview ->
                            interview.getTemplateVersion() == null)
                    .filter(interview ->
                            getRoundIndex(interview.getInterviewRound()) == roundIndex)
                    .toList();

            if (roundInterviews.isEmpty()) {

                String previousRound = i == 0
                        ? null
                        : INTERVIEW_ROUNDS.get(i - 1);

                return buildProgressionResult(
                        applicationId,
                        referenceInterview,
                        previousRound,
                        roundName,
                        true,
                        i == 0
                                ? "The candidate is eligible for the first interview round."
                                : "The previous round was approved. The candidate can proceed to "
                                + roundName + "."
                );
            }

            boolean roundApproved = roundInterviews.stream()
                    .anyMatch(interview -> {

                        if (!"Completed".equalsIgnoreCase(
                                interview.getStatus())) {
                            return false;
                        }

                        boolean evaluationsSubmitted =
                                interviewEvaluationService
                                        .hasAllAssignedEvaluationsSubmitted(
                                                interview.getId()
                                        );

                        if (!evaluationsSubmitted) {
                            return false;
                        }

                        return decisionRepository
                                .existsByCompanyIdAndInterviewIdAndDecision(
                                        companyId,
                                        interview.getId(),
                                        InterviewRoundDecision.Decision.APPROVED
                                );
                    });

            if (!roundApproved) {

                String followingRound =
                        i + 1 < INTERVIEW_ROUNDS.size()
                                ? INTERVIEW_ROUNDS.get(i + 1)
                                : null;

                return buildProgressionResult(
                        applicationId,
                        referenceInterview,
                        roundName,
                        followingRound,
                        false,
                        "The " + roundName
                                + " must be completed, all assigned interviewers "
                                + "must submit their evaluations, and the "
                                + "Recruitment Manager must approve the round "
                                + "before the candidate can proceed."
                );
            }
        }

        return buildProgressionResult(
                applicationId,
                referenceInterview,
                INTERVIEW_ROUNDS.get(INTERVIEW_ROUNDS.size() - 1),
                null,
                false,
                "The candidate has completed all legacy interview rounds. "
                        + "There are no further rounds to schedule."
        );
    }

// ------------------------------------------------------------
// BUILD INTERVIEW PROGRESSION RESPONSE
// ------------------------------------------------------------

    private Map<String, Object> buildProgressionResult(
            Long applicationId,
            Interview interview,
            String currentRound,
            String nextRound,
            boolean canProceed,
            String message) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("applicationId", applicationId);
        result.put("candidateName", interview.getCandidateName());
        result.put("candidateEmail", interview.getCandidateEmail());
        result.put("vacancyId", interview.getVacancyId());
        result.put("vacancyTitle", interview.getVacancyTitle());

        result.put(
                "templateVersionId",
                interview.getTemplateVersion() == null
                        ? null
                        : interview.getTemplateVersion().getId()
        );

        result.put("currentRound", currentRound);
        result.put("nextRound", nextRound);
        result.put("canProceed", canProceed);
        result.put("message", message);

        return result;
    }

    // ------------------------------------------------------------
    // GET SINGLE INTERVIEW
    // ------------------------------------------------------------

    @Transactional(readOnly = true)
    public InterviewDTO get(Long id) {

        Long companyId = authService.getCurrentCompanyId();

        return toDto(find(id, companyId));
    }

    // ------------------------------------------------------------
    // LIST ALL COMPANY INTERVIEWS
    // ------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<InterviewDTO> list(String status, LocalDate date) {

        Long companyId = authService.getCurrentCompanyId();

        return interviewRepository
                .findByCompanyIdOrderByInterviewDateAscInterviewTimeAsc(companyId)
                .stream()
                .filter(interview ->
                        status == null
                                || status.isBlank()
                                || (interview.getStatus() != null
                                && interview.getStatus().equalsIgnoreCase(
                                status.trim())))
                .filter(interview ->
                        date == null
                                || (interview.getInterviewDate() != null
                                && interview.getInterviewDate().equals(date)))
                .map(this::toDto)
                .toList();
    }

    // ------------------------------------------------------------
    // GET INTERVIEWS ASSIGNED TO CURRENT INTERVIEWER
    // ------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<InterviewDTO> getMyAssignedInterviews() {

        Long companyId = authService.getCurrentCompanyId();
        Long employeeId = permissionService.currentUserId();

        if (employeeId == null) {
            throw new BusinessException(
                    "Unable to identify the logged-in employee."
            );
        }

        return assignmentRepository
                .findByCompanyIdAndEmployeeId(companyId, employeeId)
                .stream()
                .map(InterviewEvaluatorAssignment::getInterviewId)
                .filter(Objects::nonNull)
                .distinct()
                .map(id -> interviewRepository
                        .findByIdAndCompanyId(id, companyId)
                        .orElse(null))
                .filter(Objects::nonNull)
                .map(this::toDto)
                .toList();
    }

    // ------------------------------------------------------------
    // DELETE INTERVIEW
    // ------------------------------------------------------------

    public void delete(Long id) {

        Long companyId = authService.getCurrentCompanyId();
        Interview interview = find(id, companyId);

        if ("Completed".equalsIgnoreCase(interview.getStatus())) {
            throw new BusinessException(
                    "Completed interviews cannot be deleted."
            );
        }

        if (!"Cancelled".equalsIgnoreCase(interview.getStatus())) {

            try {
                interviewEmailService.sendCancellationNotification(interview);

            } catch (Exception exception) {
                log.error(
                        "Failed to process cancellation emails before deleting interview ID {}: {}",
                        interview.getId(),
                        exception.getMessage(),
                        exception
                );
            }
        }

        audit(
                "INTERVIEW_DELETED",
                interview,
                "Deleted interview for " + interview.getCandidateName()
        );

        assignmentRepository.deleteByCompanyIdAndInterviewId(companyId, id);

        interviewRepository.delete(interview);
    }

    // ------------------------------------------------------------
    // APPLY AND VALIDATE INTERVIEW DETAILS
    // ------------------------------------------------------------

    private void apply(
            Interview interview,
            InterviewRequestDTO request,
            Long companyId) {

        if (request == null) {
            throw new BusinessException("Interview details are required.");
        }

        requireText(request.candidateName(), "Candidate name");
        requireText(request.candidateEmail(), "Candidate email");
        requireText(request.vacancyTitle(), "Vacancy title");
        requireText(request.interviewRound(), "Interview round");
        requireText(request.interviewType(), "Interview type");

        if (request.interviewDate() == null) {
            throw new BusinessException("Interview date is required.");
        }

        if (request.interviewTime() == null) {
            throw new BusinessException("Interview time is required.");
        }

        String email = request.candidateEmail().trim();

        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new BusinessException(
                    "Enter a valid candidate email address."
            );
        }

        int duration = request.durationMinutes() == null
                ? 60
                : request.durationMinutes();

        if (duration <= 0 || duration > 480) {
            throw new BusinessException(
                    "Interview duration must be between 1 and 480 minutes."
            );
        }

        String type = request.interviewType().trim();

        if (!type.equalsIgnoreCase("Online")
                && !type.equalsIgnoreCase("Physical")) {
            throw new BusinessException(
                    "Interview type must be Online or Physical."
            );
        }

        String normalizedType =
                type.equalsIgnoreCase("online") ? "Online" : "Physical";

        // Resolve interviewers using IDs or the supplied employee name.
        List<UserSummaryDTO> selectedUsers =
                resolveRequestedInterviewers(request);

        String interviewerName;

        if (selectedUsers.isEmpty()) {

            interviewerName = blankToNull(request.interviewerName());

        } else {

            interviewerName = selectedUsers.stream()
                    .map(UserSummaryDTO::getFullName)
                    .filter(name -> name != null && !name.isBlank())
                    .collect(Collectors.joining(", "));

            interviewerName = blankToNull(interviewerName);
        }

        PhysicalLocation selectedPhysicalLocation = null;

        if ("Physical".equals(normalizedType)) {

            if (request.physicalLocationId() == null) {
                throw new BusinessException(
                        "Please select a physical interview location."
                );
            }

            selectedPhysicalLocation =
                    physicalLocationRepository
                            .findByIdAndCompanyId(
                                    request.physicalLocationId(),
                                    companyId
                            )
                            .orElseThrow(() ->
                                    new ResourceNotFoundException(
                                            "Physical location",
                                            "id",
                                            request.physicalLocationId()
                                    )
                            );

            if (!"Active".equalsIgnoreCase(
                    selectedPhysicalLocation.getStatus())) {

                throw new BusinessException(
                        "The selected physical location is inactive. "
                                + "Please select an active location."
                );
            }
        }

        interview.setApplicationId(request.applicationId());
        interview.setCandidateName(request.candidateName().trim());
        interview.setCandidateEmail(email);
        interview.setVacancyId(request.vacancyId());
        interview.setVacancyTitle(request.vacancyTitle().trim());
        interview.setInterviewRound(request.interviewRound().trim());
        interview.setInterviewDate(request.interviewDate());
        interview.setInterviewTime(request.interviewTime());
        interview.setDurationMinutes(duration);
        interview.setInterviewerName(interviewerName);
        interview.setInterviewType(normalizedType);

        if ("Online".equals(normalizedType)) {

            interview.setMeetingLink(blankToNull(request.meetingLink()));
            interview.setPhysicalLocation(null);
            interview.setLocation(null);

        } else {

            interview.setMeetingLink(null);
            interview.setPhysicalLocation(selectedPhysicalLocation);
            interview.setLocation(buildLocationLabel(selectedPhysicalLocation));
        }

        interview.setNotes(blankToNull(request.notes()));

        if (interview.getStatus() == null
                || interview.getStatus().isBlank()) {
            interview.setStatus("Scheduled");
        }

        if (interview.getInvitationStatus() == null
                || interview.getInvitationStatus().isBlank()) {
            interview.setInvitationStatus("Not sent");
        }
    }

    // ------------------------------------------------------------
    // BUILD LOCATION LABEL
    // ------------------------------------------------------------

    private String buildLocationLabel(PhysicalLocation location) {

        if (location == null) {
            return null;
        }

        List<String> parts = new ArrayList<>();

        if (location.getName() != null
                && !location.getName().isBlank()) {
            parts.add(location.getName());
        }

        if (location.getBuilding() != null
                && !location.getBuilding().isBlank()) {
            parts.add(location.getBuilding());
        }

        if (location.getRoomNumber() != null
                && !location.getRoomNumber().isBlank()) {
            parts.add("Room " + location.getRoomNumber());
        }

        return parts.isEmpty()
                ? null
                : String.join(", ", parts);
    }

    // ------------------------------------------------------------
// RESOLVE INTERVIEWERS FROM IDS OR EMPLOYEE NAME
// ------------------------------------------------------------

    private List<UserSummaryDTO> resolveRequestedInterviewers(
            InterviewRequestDTO request
    ) {
        if (request == null) {
            return List.of();
        }

        // Explicit interviewer IDs take priority.
        if (request.interviewerIds() != null
                && !request.interviewerIds().isEmpty()) {
            return resolveInterviewerUsers(request.interviewerIds());
        }

        // If IDs were not supplied, resolve the interviewer by name.
        String interviewerName = blankToNull(request.interviewerName());

        if (interviewerName != null) {
            return resolveInterviewerByName(interviewerName);
        }

        return List.of();
    }

// ------------------------------------------------------------
// GET RESOLVED INTERVIEWER IDS
// ------------------------------------------------------------

    private List<Long> getRequestedInterviewerIds(
            InterviewRequestDTO request
    ) {
        return resolveRequestedInterviewers(request).stream()
                .map(UserSummaryDTO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }


    // ------------------------------------------------------------
    // RESOLVE INTERVIEWER BY EMPLOYEE NAME
    // ------------------------------------------------------------

    private List<UserSummaryDTO> resolveInterviewerByName(
            String requestedName) {

        if (requestedName == null || requestedName.isBlank()) {
            throw new BusinessException(
                    "Interviewer name is required."
            );
        }

        String normalizedRequestedName = requestedName.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);

        // Get employees belonging to the current company.
        String companyRef = authService.getCurrentCompanyRef();

        List<UserSummaryDTO> companyUsers =
                employeeDirectory.findByCompanyRef(companyRef);

        if (companyUsers == null || companyUsers.isEmpty()) {
            throw new BusinessException(
                    "No employees were found in your company."
            );
        }

        // Match the complete employee name, ignoring case
        // and extra spaces.
        List<UserSummaryDTO> matchingUsers = companyUsers.stream()
                .filter(Objects::nonNull)
                .filter(user ->
                        user.getId() != null
                                && user.getFullName() != null
                                && !user.getFullName().isBlank())
                .filter(user -> user.getFullName()
                        .trim()
                        .replaceAll("\\s+", " ")
                        .toLowerCase(Locale.ROOT)
                        .equals(normalizedRequestedName))
                .toList();

        if (matchingUsers.isEmpty()) {
            throw new BusinessException(
                    "No employee named '" + requestedName
                            + "' was found in your company. "
                            + "Please check the employee's full name."
            );
        }

        if (matchingUsers.size() > 1) {
            throw new BusinessException(
                    "More than one employee matches the name '"
                            + requestedName
                            + "'. Please provide a more specific name."
            );
        }

        return matchingUsers;
    }


    // ------------------------------------------------------------
    // RESOLVE AND VALIDATE INTERVIEWERS
    // ------------------------------------------------------------

    private List<UserSummaryDTO> resolveInterviewerUsers(
            List<Long> requestedIds) {

        if (requestedIds == null) {
            return List.of();
        }

        List<Long> ids = requestedIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (ids.size() != requestedIds.size()) {
            throw new BusinessException(
                    "Interviewer IDs must be valid and unique."
            );
        }

        if (ids.isEmpty()) {
            return List.of();
        }

        String companyRef = authService.getCurrentCompanyRef();

        List<UserSummaryDTO> companyUsers =
                employeeDirectory.findByCompanyRef(companyRef);

        Map<Long, UserSummaryDTO> usersById = new LinkedHashMap<>();

        for (UserSummaryDTO user : companyUsers) {
            if (user.getId() != null) {
                usersById.put(user.getId(), user);
            }
        }

        List<UserSummaryDTO> selectedUsers = new ArrayList<>();

        for (Long id : ids) {

            UserSummaryDTO user = usersById.get(id);

            if (user == null) {
                throw new BusinessException(
                        "One or more selected interviewers do not belong to your company."
                );
            }

            if (user.getFullName() == null
                    || user.getFullName().isBlank()) {
                throw new BusinessException(
                        "A selected interviewer does not have a valid display name."
                );
            }

            selectedUsers.add(user);
        }

        return selectedUsers;
    }

    // ------------------------------------------------------------
    // SYNCHRONIZE INTERVIEWER ASSIGNMENTS
    // ------------------------------------------------------------

    private void syncAssignmentUsers(
            Interview interview,
            List<UserSummaryDTO> selectedUsers,
            Long companyId) {

        List<InterviewEvaluatorAssignment> existingAssignments =
                assignmentRepository.findByCompanyIdAndInterviewId(
                        companyId,
                        interview.getId()
                );

        Set<Long> selectedIds = selectedUsers.stream()
                .map(UserSummaryDTO::getId)
                .collect(Collectors.toSet());

        Set<Long> existingIds = existingAssignments.stream()
                .map(InterviewEvaluatorAssignment::getEmployeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<InterviewEvaluatorAssignment> assignmentsToRemove =
                existingAssignments.stream()
                        .filter(assignment ->
                                !selectedIds.contains(
                                        assignment.getEmployeeId()))
                        .toList();

        if (!assignmentsToRemove.isEmpty()) {
            assignmentRepository.deleteAll(assignmentsToRemove);
            assignmentRepository.flush();
        }

        Long assignedBy = permissionService.currentUserId();

        for (UserSummaryDTO user : selectedUsers) {

            if (!existingIds.contains(user.getId())) {
                assignmentRepository.save(
                        new InterviewEvaluatorAssignment(
                                companyId,
                                interview.getId(),
                                user.getId(),
                                assignedBy
                        )
                );
            }
        }
    }

    // ------------------------------------------------------------
// SYNCHRONIZE INTERVIEWER ASSIGNMENTS
// ------------------------------------------------------------

    private void syncAssignments(
            Interview interview,
            InterviewRequestDTO request,
            Long companyId) {

        // Preserve existing assignments when no interviewer information
        // was supplied in an update request.
        if (request.interviewerIds() == null
                && blankToNull(request.interviewerName()) == null) {
            return;
        }

        List<UserSummaryDTO> selectedUsers =
                resolveRequestedInterviewers(request);

        syncAssignmentUsers(interview, selectedUsers, companyId);
    }

    // ------------------------------------------------------------
    // FIND INTERVIEW WITH COMPANY ISOLATION
    // ------------------------------------------------------------

    private Interview find(Long id, Long companyId) {

        return interviewRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Interview",
                                "id",
                                id
                        )
                );
    }

    // ------------------------------------------------------------
    // VALIDATION / HELPER METHODS
    // ------------------------------------------------------------

    private void requireText(String value, String field) {

        if (value == null || value.isBlank()) {
            throw new BusinessException(field + " is required.");
        }
    }

    private String blankToNull(String value) {

        return value == null || value.isBlank()
                ? null
                : value.trim();
    }

    // ------------------------------------------------------------
    // MAP INTERVIEW ENTITY TO DTO
    // ------------------------------------------------------------

    private InterviewDTO toDto(Interview interview) {

        List<Long> interviewerIds =
                assignmentRepository.findByCompanyIdAndInterviewId(
                                interview.getCompanyId(),
                                interview.getId()
                        )
                        .stream()
                        .map(InterviewEvaluatorAssignment::getEmployeeId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();

        Long physicalLocationId =
                interview.getPhysicalLocation() == null
                        ? null
                        : interview.getPhysicalLocation().getId();

        Long templateVersionId =
                interview.getTemplateVersion() == null
                        ? null
                        : interview.getTemplateVersion().getId();

        return new InterviewDTO(
                interview.getId(),
                interview.getApplicationId(),
                interview.getCandidateName(),
                interview.getCandidateEmail(),
                interview.getVacancyId(),
                interview.getVacancyTitle(),
                interview.getInterviewRound(),
                interview.getInterviewDate(),
                interview.getInterviewTime(),
                interview.getDurationMinutes(),
                interview.getInterviewerName(),
                interview.getInterviewType(),
                interview.getMeetingLink(),
                interview.getLocation(),
                interview.getStatus(),
                interview.getInvitationStatus(),
                interview.getNotes(),
                interview.getCreatedBy(),
                interview.getCreatedAt(),
                interview.getUpdatedAt(),
                interviewerIds,
                physicalLocationId,
                templateVersionId
        );
    }

    // ------------------------------------------------------------
    // AUDIT LOGGING
    // ------------------------------------------------------------

    private void audit(
            String action,
            Interview interview,
            String description) {

        try {
            auditService.logAction(
                    action,
                    "Interview",
                    interview.getId(),
                    description,
                    authService.getCurrentCompanyRef()
            );

        } catch (Exception ignored) {
            // Audit failure should not prevent the interview operation.
        }
    }
}
