package com.airella.hrm.tools;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.repository.AuditLogRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writes the audit trail. Never throws: a failing audit write must not break the chat,
 * but it is logged loudly so we notice.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_VALUE_LENGTH = 200;
    private static final int MAX_DETAIL_LENGTH = 500;
    private static final Set<String> SENSITIVE_KEY_PARTS =
            Set.of("password", "token", "secret", "authorization", "jwt");

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    // REQUIRES_NEW so the audit row is saved even if the chat transaction rolls back.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UserContext user,
                       String toolName,
                       Map<String, Object> arguments,
                       AuditLog.Outcome outcome,
                       String detail) {
        try {
            AuditLog entry = new AuditLog();
            entry.setUserId(user.userId());
            entry.setUserEmail(user.email());
            entry.setUserRole(user.role());
            entry.setToolName(toolName);
            entry.setArgumentsJson(toSafeJson(arguments));
            entry.setOutcome(outcome);
            entry.setDetail(truncate(detail, MAX_DETAIL_LENGTH));
            auditLogRepository.save(entry);
        } catch (Exception ex) {
            log.error("Failed to write audit log for tool {}: {}", toolName, ex.getMessage());
        }
    }

    String toSafeJson(Map<String, Object> arguments) {
        if (arguments == null || arguments.isEmpty()) {
            return null;
        }
        Map<String, Object> safe = new LinkedHashMap<>();
        arguments.forEach((key, value) -> {
            if (isSensitive(key)) {
                safe.put(key, "***");
            } else {
                safe.put(key, value == null ? null : truncate(String.valueOf(value), MAX_VALUE_LENGTH));
            }
        });
        try {
            return objectMapper.writeValueAsString(safe);
        } catch (JsonProcessingException ex) {
            return "{\"error\":\"arguments could not be serialized\"}";
        }
    }

    private boolean isSensitive(String key) {
        String lower = key == null ? "" : key.toLowerCase(Locale.ROOT);
        return SENSITIVE_KEY_PARTS.stream().anyMatch(lower::contains);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 3) + "...";
    }
}