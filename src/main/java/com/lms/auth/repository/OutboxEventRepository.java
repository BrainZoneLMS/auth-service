package com.lms.auth.repository;

import com.lms.auth.entity.OutboxEvent;
import com.lms.auth.entity.OutboxEvent.OutboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Spring Data JPA Repository cho thực thể {@link OutboxEvent}.
 * Phục vụ Transactional Outbox Pattern, tận dụng partial index idx_outbox_pending.
 */
@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Query("SELECT e FROM OutboxEvent e WHERE e.status IN :statuses AND e.retryCount < :maxRetries ORDER BY e.createdAt ASC")
    List<OutboxEvent> findPendingEvents(
            @Param("statuses") Collection<OutboxStatus> statuses,
            @Param("maxRetries") int maxRetries,
            Pageable pageable
    );
}
