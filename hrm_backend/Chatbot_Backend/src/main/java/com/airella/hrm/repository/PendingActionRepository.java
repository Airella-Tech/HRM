package com.airella.hrm.repository;

import com.airella.hrm.entity.PendingAction;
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
public interface PendingActionRepository extends JpaRepository<PendingAction, UUID> {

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
    /** Only the owner can ever load their own pending action. */
    Optional<PendingAction> findByIdAndUserId(UUID id, Long userId);

    /** Atomic status change: returns 0 if it was no longer in the expected status (double click, replay). */
    @Modifying
    @Query("update PendingAction p set p.status = :to, p.resolvedAt = :now "
            + "where p.id = :id and p.status = :from")
    int transition(@Param("id") UUID id,
                   @Param("from") PendingAction.Status from,
                   @Param("to") PendingAction.Status to,
                   @Param("now") Instant now);
}