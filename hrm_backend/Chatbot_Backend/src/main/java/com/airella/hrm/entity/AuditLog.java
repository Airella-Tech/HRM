package com.airella.hrm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** One row per tool call (or denied / confirmed / cancelled step). */
@Entity
@Table(
        name = "audit_logs",
        indexes = {
                @Index(name = "idx_audit_user_created", columnList = "user_id, created_at"),
                @Index(name = "idx_audit_tool", columnList = "tool_name")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    public enum Outcome {
        SUCCESS,
        DENIED,
        FAILED,
        CONFIRMATION_REQUESTED,
        CONFIRMED,
        CANCELLED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "user_email", length = 200)
    private String userEmail;

    @Column(name = "user_role", nullable = false, length = 50)
    private String userRole;

    @Column(name = "tool_name", nullable = false, length = 100)
    private String toolName;

    @Column(name = "arguments_json", columnDefinition = "text")
    private String argumentsJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 30)
    private Outcome outcome;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}