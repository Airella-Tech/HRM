package com.airella.hrm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** A changing action the AI proposed, waiting for the user to press Confirm. */
@Entity
@Table(
        name = "pending_actions",
        indexes = {
                @Index(
                        name = "idx_pending_actions_owner",
                        columnList = "user_id, active_area, status"
                )
        }
        indexes = @Index(name = "idx_pending_user_status", columnList = "user_id, status")
)
@Getter
@Setter
@NoArgsConstructor
public class PendingAction {

    public enum Status { PENDING, CONFIRMED, CANCELLED, EXPIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "active_area", nullable = false, length = 30)
    private String activeArea;
    @Column(name = "user_role", nullable = false, length = 50)
    private String userRole;

    @Column(name = "action_type", nullable = false, length = 50)
    private String actionType;
    @Column(name = "tool_name", nullable = false, length = 100)
    private String toolName;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;
    @Column(name = "arguments_json", columnDefinition = "text")
    private String argumentsJson;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    @Column(name = "summary", length = 500)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PendingActionStatus status = PendingActionStatus.PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    private Status status = Status.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        updatedAt = now;

        if (status == null) {
            status = PendingActionStatus.PENDING;
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}