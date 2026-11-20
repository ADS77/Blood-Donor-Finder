package com.bd.blooddonorfinder.shared.infrastructure.audit.audit;

import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditLog;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    List<AuditLog> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<AuditLog> findByUserIdAndAuditEventOrderByCreatedAtDesc(UUID userId, AuditEvent auditEvent);

    List<AuditLog> findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(
            UUID userId, Instant after);
}
