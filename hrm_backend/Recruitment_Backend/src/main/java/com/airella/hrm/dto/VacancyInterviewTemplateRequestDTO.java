package com.airella.hrm.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record VacancyInterviewTemplateRequestDTO(

        @NotNull(message = "Interview template ID is required.")
        @Positive(message = "Interview template ID must be positive.")
        Long templateId

) {}