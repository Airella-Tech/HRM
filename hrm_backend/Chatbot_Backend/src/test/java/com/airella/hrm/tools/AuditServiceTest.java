package com.airella.hrm.tools;

import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.repository.AuditLogRepository;
import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private AuditService auditService() {
        return new AuditService(auditLogRepository, new ObjectMapper());
    }

    private final UserContext hrUser = new UserContext("jwt", 5L, "hr@test.com", "HR");

    @Test
    void recordsUserToolAndOutcome() {
        auditService().record(hrUser, "list_pending_leaves", Map.of("status", "PENDING"),
                AuditLog.Outcome.SUCCESS, "3 rows");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(5L);
        assertThat(saved.getUserRole()).isEqualTo("HR");
        assertThat(saved.getToolName()).isEqualTo("list_pending_leaves");
        assertThat(saved.getOutcome()).isEqualTo(AuditLog.Outcome.SUCCESS);
        assertThat(saved.getArgumentsJson()).contains("PENDING");
    }

    @Test
    void masksSensitiveArgumentsAndTruncatesLongValues() {
        String json = auditService().toSafeJson(Map.of(
                "password", "hunter2",
                "note", "x".repeat(500)));

        assertThat(json).doesNotContain("hunter2");
        assertThat(json).contains("***");
        assertThat(json.length()).isLessThan(400);
    }

    @Test
    void auditFailureNeverBreaksTheCaller() {
        when(auditLogRepository.save(any())).thenThrow(new RuntimeException("db down"));

        assertThatCode(() -> auditService().record(hrUser, "any_tool", null,
                AuditLog.Outcome.FAILED, "boom"))
                .doesNotThrowAnyException();
    }
}