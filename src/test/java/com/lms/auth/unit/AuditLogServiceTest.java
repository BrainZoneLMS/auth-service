package com.lms.auth.unit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.auth.dto.response.AuditLogResponse;
import com.lms.auth.entity.AuditLog;
import com.lms.auth.repository.AuditLogRepository;
import com.lms.auth.service.AuditLogService;
import com.lms.common.dto.api.PageResponse;
import com.lms.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private ObjectMapper objectMapper;
    private AuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        auditLogService = new AuditLogService(auditLogRepository, objectMapper);
    }

    @Test
    @DisplayName("Ghi nhật ký kiểm toán thành công và tự động redact mật khẩu/token trong metadata")
    void record_Success_RedactsSensitiveData() {
        UUID actorId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        Map<String, Object> metadata = Map.of(
                "password", "secretPassword123",
                "refreshToken", "raw-refresh-token",
                "reason", "Admin role updated",
                "email", "admin@lms.com"
        );

        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AuditLog result = auditLogService.record(
                actorId,
                targetId,
                "USER_ROLES_UPDATED",
                "USER",
                targetId.toString(),
                metadata,
                "127.0.0.1",
                "Mozilla/5.0"
        );

        assertNotNull(result);
        assertEquals("USER_ROLES_UPDATED", result.getAction());
        assertEquals(actorId, result.getActorUserId());
        assertEquals(targetId, result.getTargetUserId());
        assertEquals("127.0.0.1", result.getIpAddress());
        assertEquals("Mozilla/5.0", result.getUserAgent());

        // Kiểm tra metadata đã redact dữ liệu nhạy cảm
        assertTrue(result.getMetadata().contains("[REDACTED]"));
        assertFalse(result.getMetadata().contains("secretPassword123"));
        assertFalse(result.getMetadata().contains("raw-refresh-token"));
        assertTrue(result.getMetadata().contains("Admin role updated"));
    }

    @Test
    @DisplayName("Tra cứu danh sách audit log phân trang qua Specification thành công")
    @SuppressWarnings("unchecked")
    void searchAuditLogs_Success() {
        UUID actorId = UUID.randomUUID();
        AuditLog auditLog = AuditLog.builder()
                .auditLogId(UUID.randomUUID())
                .actorUserId(actorId)
                .action("LOGIN_SUCCEEDED")
                .resourceType("AUTH")
                .metadata("{\"loginMethod\":\"PASSWORD\"}")
                .createdAt(Instant.now())
                .build();

        Page<AuditLog> page = new PageImpl<>(List.of(auditLog), PageRequest.of(0, 10), 1);
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

        PageResponse<AuditLogResponse> response = auditLogService.searchAuditLogs(
                actorId, null, "LOGIN_SUCCEEDED", "AUTH", null, null, PageRequest.of(0, 10)
        );

        assertNotNull(response);
        assertEquals(1, response.getContent().size());
        assertEquals("LOGIN_SUCCEEDED", response.getContent().get(0).getAction());
        assertEquals(actorId, response.getContent().get(0).getActorUserId());
        assertEquals(1, response.getTotalElements());
    }

    @Test
    @DisplayName("Xem chi tiết audit log theo ID thành công")
    void getAuditLogById_Success() {
        UUID logId = UUID.randomUUID();
        AuditLog auditLog = AuditLog.builder()
                .auditLogId(logId)
                .action("USER_LOCKED")
                .metadata("{\"reason\":\"Fraud alert\"}")
                .createdAt(Instant.now())
                .build();

        when(auditLogRepository.findById(logId)).thenReturn(Optional.of(auditLog));

        AuditLogResponse response = auditLogService.getAuditLogById(logId);

        assertNotNull(response);
        assertEquals(logId, response.getAuditLogId());
        assertEquals("USER_LOCKED", response.getAction());
    }

    @Test
    @DisplayName("Xem chi tiết audit log ném ResourceNotFoundException khi không tồn tại")
    void getAuditLogById_NotFound_ThrowsException() {
        UUID nonExistentId = UUID.randomUUID();
        when(auditLogRepository.findById(nonExistentId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> auditLogService.getAuditLogById(nonExistentId));
    }
}
