
package com.airella.hrm.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "interview_template_criteria",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_round_criteria_key",
                        columnNames = {"round_id", "criteria_key"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class InterviewTemplateCriteria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "round_id", nullable = false)
    private InterviewTemplateRound round;

    @Column(name = "criteria_key", nullable = false, length = 100)
    private String criteriaKey;

    @Column(name = "criteria_name", nullable = false, length = 150)
    private String criteriaName;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private Boolean required = true;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;
}
