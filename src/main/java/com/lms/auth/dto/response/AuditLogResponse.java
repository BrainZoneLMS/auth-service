package com.lms.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Response DTO nhật ký kiểm toán dành cho Admin (GET /api/v1/admin/audit-logs).
 * Chỉ đọc (read-only), dữ liệu nhạy cảm đã được loại bỏ/redact.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogResponse {

    private UUID auditLogId;

    private UUID actorUserId;

    private UUID targetUserId;

    private String action;

    private String resourceType;

    private String resourceId;

    private Object metadata;

    private String ipAddress;

    private String userAgent;

    private Instant createdAt;
}
