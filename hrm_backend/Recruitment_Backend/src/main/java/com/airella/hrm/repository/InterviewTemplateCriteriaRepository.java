package com.airella.hrm.repository;

import com.airella.hrm.model.InterviewTemplateCriteria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InterviewTemplateCriteriaRepository
        extends JpaRepository<InterviewTemplateCriteria, Long> {

    List<InterviewTemplateCriteria>
    findAllByRound_IdOrderByDisplayOrderAsc(Long roundId);

    boolean existsByRound_IdAndCriteriaKeyIgnoreCase(
            Long roundId, String criteriaKey);
}