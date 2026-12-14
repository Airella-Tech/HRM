package com.airella.hrm.repository;

import com.airella.hrm.entity.PendingAction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}