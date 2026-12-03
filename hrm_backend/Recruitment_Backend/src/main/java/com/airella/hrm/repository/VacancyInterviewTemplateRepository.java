package com.airella.hrm.repository;

import com.airella.hrm.model.VacancyInterviewTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VacancyInterviewTemplateRepository
        extends JpaRepository<VacancyInterviewTemplate, Long> {

    Optional<VacancyInterviewTemplate> findByCompanyIdAndVacancyId(
            Long companyId, Long vacancyId);

    List<VacancyInterviewTemplate> findAllByCompanyId(Long companyId);

    boolean existsByCompanyIdAndVacancyId(
            Long companyId, Long vacancyId);

    Optional<VacancyInterviewTemplate> findByIdAndCompanyId(
            Long id, Long companyId);

}