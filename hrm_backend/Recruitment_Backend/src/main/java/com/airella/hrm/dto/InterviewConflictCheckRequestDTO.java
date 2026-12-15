package com.airella.hrm.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record InterviewConflictCheckRequestDTO(
        LocalDate interviewDate,
        LocalTime interviewTime,
        Integer durationMinutes,
        List<Long> interviewerIds,
        String interviewerName
) {
}