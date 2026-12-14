
package com.airella.hrm.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "pending_actions",
        indexes = {
                @Index(
                        name = "idx_pending_actions_owner",
                        columnList = "user_id, active_area, status"
                ),
                @Index(
                        name = "idx_pending_user_status",
                        columnList = "user_id, status"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class PendingAction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "active_area", nullable = false, length = 30)
    private String activeArea;

    // Used by tool-based confirmation.
    @Column(name = "user_role", length = 50)
    private String userRole;

    // Used by recruitment pending actions.
    @Column(name = "action_type", length = 50)
    private String actionType;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    // Used by tool-based confirmation.
    @Column(name = "tool_name", length = 100)
    private String toolName;

    @Column(name = "arguments_json", columnDefinition = "TEXT")
    private String argumentsJson;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PendingActionStatus status = PendingActionStatus.PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }

        if (status == null) {
            status = PendingActionStatus.PENDING;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
