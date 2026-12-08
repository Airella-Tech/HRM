package com.airella.hrm.repository;

import com.airella.hrm.entity.PendingAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PendingActionRepository extends JpaRepository<PendingAction, UUID> {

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