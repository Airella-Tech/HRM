package com.airella.hrm.repository;

import com.airella.hrm.model.InterviewTemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InterviewTemplateVersionRepository
        extends JpaRepository<InterviewTemplateVersion, Long> {

    List<InterviewTemplateVersion> findAllByTemplate_IdOrderByVersionNumberDesc(
            Long templateId);

    Optional<InterviewTemplateVersion> findTopByTemplate_IdOrderByVersionNumberDesc(
            Long templateId);

    Optional<InterviewTemplateVersion> findByIdAndTemplate_CompanyId(
            Long id, Long companyId);
}