package com.airella.hrm.repository;

import com.airella.hrm.model.InterviewTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InterviewTemplateRepository
        extends JpaRepository<InterviewTemplate, Long> {

    List<InterviewTemplate> findAllByCompanyId(Long companyId);

    Optional<InterviewTemplate> findByIdAndCompanyId(
            Long id, Long companyId);

    boolean existsByCompanyIdAndNameIgnoreCase(
            Long companyId, String name);

}