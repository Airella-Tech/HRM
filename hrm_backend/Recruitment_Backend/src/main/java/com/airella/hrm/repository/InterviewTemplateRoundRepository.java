package com.airella.hrm.repository;

import com.airella.hrm.model.InterviewTemplateRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InterviewTemplateRoundRepository
        extends JpaRepository<InterviewTemplateRound, Long> {

    List<InterviewTemplateRound>
    findAllByTemplateVersion_IdOrderByRoundOrderAsc(Long templateVersionId);

    Optional<InterviewTemplateRound> findByIdAndTemplateVersion_Id(
            Long id, Long templateVersionId);
}