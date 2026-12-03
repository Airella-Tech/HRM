
package com.airella.hrm.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "vacancy_interview_templates",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_company_vacancy_interview_template",
                        columnNames = {"company_id", "vacancy_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class VacancyInterviewTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    // References job_vacancies.id.
    // Kept as a scalar ID to match the existing recruitment module design.
    @Column(name = "vacancy_id", nullable = false)
    private Long vacancyId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    private InterviewTemplateVersion templateVersion;

    @Column(name = "assigned_at", nullable = false)
    private LocalDateTime assignedAt;

    @Column(name = "assigned_by", nullable = false)
    private Long assignedBy;

    @PrePersist
    protected void onCreate() {
        assignedAt = LocalDateTime.now();
    }
}
