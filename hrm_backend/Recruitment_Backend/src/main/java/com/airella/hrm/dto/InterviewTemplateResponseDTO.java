
package com.airella.hrm.dto;

import java.time.LocalDateTime;
import java.util.List;

public record InterviewTemplateResponseDTO(

        Long templateId,
        String name,
        String description,
        Boolean active,

        Long versionId,
        Integer versionNumber,
        LocalDateTime versionCreatedAt,

        List<RoundResponseDTO> rounds

) {

    public record RoundResponseDTO(

            Long roundId,
            String roundName,
            Integer roundOrder,
            Integer durationMinutes,

            List<CriteriaResponseDTO> criteria

    ) {}

    public record CriteriaResponseDTO(

            Long criteriaId,
            String criteriaKey,
            String criteriaName,
            String description,
            Boolean required,
            Integer displayOrder

    ) {}
}
