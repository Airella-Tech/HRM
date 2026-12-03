
package com.airella.hrm.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "interview_template_rounds",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_template_round_order",
                        columnNames = {"template_version_id", "round_order"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class InterviewTemplateRound {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    private InterviewTemplateVersion templateVersion;

    @Column(name = "round_name", nullable = false, length = 150)
    private String roundName;

    @Column(name = "round_order", nullable = false)
    private Integer roundOrder;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;
}
