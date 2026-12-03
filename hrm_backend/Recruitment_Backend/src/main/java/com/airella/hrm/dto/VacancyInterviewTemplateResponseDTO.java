package com.airella.hrm.dto;

import java.time.LocalDateTime;

public record VacancyInterviewTemplateResponseDTO(

        Long assignmentId,
        Long vacancyId,
        Long templateId,
        String templateName,
        Long templateVersionId,
        Integer versionNumber,
        LocalDateTime assignedAt,
        Long assignedBy

) {}