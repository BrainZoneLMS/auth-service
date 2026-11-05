package com.lms.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.auth.dto.response.AuditLogResponse;
import com.lms.auth.entity.AuditLog;
import com.lms.auth.repository.AuditLogRepository;
import com.lms.common.dto.api.PageResponse;
import com.lms.common.exception.ResourceNotFoundException;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Service quản lý nhật ký kiểm toán (Audit Log) cho các thao tác bảo mật và quản trị.
 * - Ghi nhận (Append-only) độc lập qua REQUIRES_NEW, tự động làm sạch (redact) dữ liệu nhạy cảm.
 * - Hỗ trợ lọc động nhiều tiêu chí qua Specification và phân trang PageResponse.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "rawpassword", "newpassword", "currentpassword", "oldpassword", "confirmpassword",
            "token", "refreshtoken", "accesstoken", "secret", "resettoken", "authorization"
    );

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    /**
     * Ghi nhận một bản ghi audit log mới vào CSDL với giao dịch độc lập (REQUIRES_NEW).
     * Đảm bảo bản ghi được commit ngay cả khi giao dịch nghiệp vụ gọi bị rollback (ví dụ LOGIN_FAILED).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog record(
            UUID actorUserId,
            UUID targetUserId,
            String action,
            String resourceType,
            String resourceId,
            Object metadata,
            String ipAddress,
            String userAgent
    ) {
        try {
            HttpServletRequest currentRequest = getCurrentHttpRequest();

            if ((ipAddress == null || ipAddress.isBlank()) && currentRequest != null) {
                ipAddress = resolveClientIp(currentRequest);
            }
            if ((userAgent == null || userAgent.isBlank()) && currentRequest != null) {
                userAgent = resolveUserAgent(currentRequest);
            }

            // Cắt độ dài chuỗi theo giới hạn của cột DB nếu vượt quá
            if (ipAddress != null && ipAddress.length() > 45) {
                ipAddress = ipAddress.substring(0, 45);
            }
            if (userAgent != null && userAgent.length() > 500) {
                userAgent = userAgent.substring(0, 500);
            }

            String sanitizedMetadataJson = serializeAndSanitizeMetadata(metadata);

            AuditLog auditLog = AuditLog.builder()
                    .actorUserId(actorUserId)
                    .targetUserId(targetUserId)
                    .action(action != null ? action.trim() : "UNKNOWN_ACTION")
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .metadata(sanitizedMetadataJson)
                    .ipAddress(ipAddress)
                    .userAgent(userAgent)
                    .createdAt(Instant.now())
                    .build();

            AuditLog saved = auditLogRepository.save(auditLog);
            log.debug("AuditLog recorded: action={}, actor={}, target={}", action, actorUserId, targetUserId);
            return saved;
        } catch (Exception ex) {
            log.error("Failed to record audit log for action [{}]: {}", action, ex.getMessage(), ex);
            return null;
        }
    }

    /**
     * Phương thức tiện ích ghi nhận audit log tự động trích xuất IP và User-Agent từ HTTP context.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog record(
            UUID actorUserId,
            UUID targetUserId,
            String action,
            String resourceType,
            String resourceId,
            Object metadata
    ) {
        return record(actorUserId, targetUserId, action, resourceType, resourceId, metadata, null, null);
    }

    /**
     * Tra cứu nhật ký kiểm toán với bộ lọc linh hoạt (Specification) và phân trang.
     */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> searchAuditLogs(
            UUID actorUserId,
            UUID targetUserId,
            String action,
            String resourceType,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (actorUserId != null) {
                predicates.add(cb.equal(root.get("actorUserId"), actorUserId));
            }
            if (targetUserId != null) {
                predicates.add(cb.equal(root.get("targetUserId"), targetUserId));
            }
            if (action != null && !action.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("action")), action.trim().toUpperCase()));
            }
            if (resourceType != null && !resourceType.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("resourceType")), resourceType.trim().toUpperCase()));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<AuditLog> pageResult = auditLogRepository.findAll(spec, pageable);

        List<AuditLogResponse> content = pageResult.getContent().stream()
                .map(this::toResponse)
                .toList();

        return PageResponse.of(
                content,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements()
        );
    }

    /**
     * Xem chi tiết một bản ghi audit log theo ID.
     */
    @Transactional(readOnly = true)
    public AuditLogResponse getAuditLogById(UUID auditLogId) {
        AuditLog auditLog = auditLogRepository.findById(auditLogId)
                .orElseThrow(() -> new ResourceNotFoundException("Audit log not found with id: " + auditLogId));
        return toResponse(auditLog);
    }

    /**
     * Chuyển đổi từ AuditLog Entity sang AuditLogResponse DTO với metadata đã deserialize.
     */
    public AuditLogResponse toResponse(AuditLog entity) {
        if (entity == null) {
            return null;
        }

        return AuditLogResponse.builder()
                .auditLogId(entity.getAuditLogId())
                .actorUserId(entity.getActorUserId())
                .targetUserId(entity.getTargetUserId())
                .action(entity.getAction())
                .resourceType(entity.getResourceType())
                .resourceId(entity.getResourceId())
                .metadata(parseMetadata(entity.getMetadata()))
                .ipAddress(entity.getIpAddress())
                .userAgent(entity.getUserAgent())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private Object parseMetadata(String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(metadataJson, Object.class);
        } catch (Exception e) {
            return metadataJson;
        }
    }

    private String serializeAndSanitizeMetadata(Object metadata) {
        if (metadata == null) {
            return "{}";
        }
        try {
            if (metadata instanceof String str) {
                if (str.isBlank()) return "{}";
                JsonNode node = objectMapper.readTree(str);
                return objectMapper.writeValueAsString(sanitizeNode(node));
            }
            JsonNode node = objectMapper.valueToTree(metadata);
            return objectMapper.writeValueAsString(sanitizeNode(node));
        } catch (Exception e) {
            log.warn("Failed to serialize metadata for audit log: {}", e.getMessage());
            return "{}";
        }
    }

    private JsonNode sanitizeNode(JsonNode node) {
        if (node == null) return null;
        if (node.isObject()) {
            ObjectNode objectNode = (ObjectNode) node.deepCopy();
            List<String> fieldNames = new ArrayList<>();
            objectNode.fieldNames().forEachRemaining(fieldNames::add);
            for (String fieldName : fieldNames) {
                if (SENSITIVE_KEYS.contains(fieldName.toLowerCase())) {
                    objectNode.put(fieldName, "[REDACTED]");
                } else {
                    objectNode.set(fieldName, sanitizeNode(objectNode.get(fieldName)));
                }
            }
            return objectNode;
        } else if (node.isArray()) {
            ArrayNode arrayNode = (ArrayNode) node.deepCopy();
            for (int i = 0; i < arrayNode.size(); i++) {
                arrayNode.set(i, sanitizeNode(arrayNode.get(i)));
            }
            return arrayNode;
        }
        return node;
    }

    private HttpServletRequest getCurrentHttpRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            return servletAttrs.getRequest();
        }
        return null;
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) return null;
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank() && !"unknown".equalsIgnoreCase(xForwardedFor)) {
            return xForwardedFor.split(",")[0].trim();
        }
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isBlank() && !"unknown".equalsIgnoreCase(xRealIp)) {
            return xRealIp.trim();
        }
        return request.getRemoteAddr();
    }

    private String resolveUserAgent(HttpServletRequest request) {
        if (request == null) return null;
        return request.getHeader("User-Agent");
    }
}
