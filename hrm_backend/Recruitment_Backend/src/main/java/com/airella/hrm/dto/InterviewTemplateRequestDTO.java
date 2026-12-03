
package com.airella.hrm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record InterviewTemplateRequestDTO(

        @NotBlank(message = "Template name is required")
        @Size(max = 150, message = "Template name cannot exceed 150 characters")
        String name,

        @Size(max = 1000, message = "Description cannot exceed 1000 characters")
        String description,

        @NotEmpty(message = "At least one interview round is required")
        List<@Valid RoundRequestDTO> rounds

) {

    public record RoundRequestDTO(

            @NotBlank(message = "Round name is required")
            @Size(max = 150)
            String roundName,

            @NotNull(message = "Round order is required")
            @Min(value = 1, message = "Round order must be at least 1")
            Integer roundOrder,

            @NotNull(message = "Duration is required")
            @Min(value = 1, message = "Duration must be at least 1 minute")
            @Max(value = 480, message = "Duration cannot exceed 480 minutes")
            Integer durationMinutes,

            @NotEmpty(message = "Each round must have at least one evaluation criterion")
            List<@Valid CriteriaRequestDTO> criteria

    ) {}

    public record CriteriaRequestDTO(

            @NotBlank(message = "Criteria key is required")
            @Size(max = 100)
            @Pattern(
                    regexp = "^[a-z][a-zA-Z0-9]*$",
                    message = "Criteria key must start with a lowercase letter and contain only letters and numbers"
            )
            String criteriaKey,

            @NotBlank(message = "Criteria name is required")
            @Size(max = 150)
            String criteriaName,

            @Size(max = 500)
            String description,

            @NotNull(message = "Required status must be specified")
            Boolean required,

            @NotNull(message = "Display order is required")
            @Min(value = 1, message = "Display order must be at least 1")
            Integer displayOrder

    ) {}
}
