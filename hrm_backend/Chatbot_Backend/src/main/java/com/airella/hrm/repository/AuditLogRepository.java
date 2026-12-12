package com.airella.hrm.repository;

import com.airella.hrm.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    List<AuditLog> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);
}