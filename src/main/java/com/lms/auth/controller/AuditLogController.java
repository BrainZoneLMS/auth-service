package com.lms.auth.controller;

import com.lms.auth.dto.response.AuditLogResponse;
import com.lms.auth.service.AuditLogService;
import com.lms.common.dto.api.ApiResponse;
import com.lms.common.dto.api.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/**
 * Controller tra cứu nhật ký kiểm toán dành cho Admin (UC-ADM-06, DES-SRV-01 §5.4).
 * Cung cấp API chỉ đọc (read-only), yêu cầu quyền ROLE_ADMIN.
 */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService auditLogService;

    /**
     * Tra cứu danh sách nhật ký kiểm toán có phân trang và bộ lọc linh hoạt.
     * GET /api/v1/admin/audit-logs
     */
    @GetMapping
    public ApiResponse<PageResponse<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) UUID actorUserId,
            @RequestParam(required = false) UUID targetUserId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PageResponse<AuditLogResponse> response = auditLogService.searchAuditLogs(
                actorUserId,
                targetUserId,
                action,
                resourceType,
                from,
                to,
                pageable
        );
        return ApiResponse.ok(response);
    }

    /**
     * Xem chi tiết một bản ghi nhật ký kiểm toán theo ID.
     * GET /api/v1/admin/audit-logs/{auditLogId}
     */
    @GetMapping("/{auditLogId}")
    public ApiResponse<AuditLogResponse> getAuditLogById(@PathVariable UUID auditLogId) {
        AuditLogResponse response = auditLogService.getAuditLogById(auditLogId);
        return ApiResponse.ok(response);
    }
}
