package com.lms.auth.repository;

import com.lms.auth.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Spring Data JPA Repository cho thực thể {@link AuditLog}.
 * Hỗ trợ truy vấn linh hoạt thông qua {@link JpaSpecificationExecutor}.
 */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {
}
