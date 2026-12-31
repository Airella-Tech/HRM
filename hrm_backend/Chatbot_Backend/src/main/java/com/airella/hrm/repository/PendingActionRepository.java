package com.airella.hrm.repository;

import com.airella.hrm.entity.PendingAction;
import com.airella.hrm.entity.PendingActionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PendingActionRepository
        extends JpaRepository<PendingAction, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p
            FROM PendingAction p
            WHERE p.id = :id
              AND p.userId = :userId
              AND p.activeArea = :activeArea
            """)
    Optional<PendingAction> findOwnedActionForUpdate(
            @Param("id") UUID id,
            @Param("userId") Long userId,
            @Param("activeArea") String activeArea
    );

    Optional<PendingAction> findByIdAndUserId(UUID id, Long userId);

    // A bulk update does not trigger @PreUpdate, so updated_at is set here.
    @Modifying
    @Query("""
            UPDATE PendingAction p
            SET p.status = :to,
                p.resolvedAt = :now,
                p.updatedAt = :now
            WHERE p.id = :id
              AND p.status = :from
            """)
    int transition(
            @Param("id") UUID id,
            @Param("from") PendingActionStatus from,
            @Param("to") PendingActionStatus to,
            @Param("now") Instant now
    );
}
