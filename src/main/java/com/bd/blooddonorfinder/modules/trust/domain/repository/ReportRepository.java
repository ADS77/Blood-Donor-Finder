package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.Report;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportEntityType;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReportRepository extends JpaRepository<Report, UUID> {

    List<Report> findByReporterId(UUID reporterId);

    List<Report> findByReportedUserId(UUID reportedUserId);

    List<Report> findByStatus(ReportStatus status);

    List<Report> findByReportedEntityTypeAndReportedEntityId(ReportEntityType entityType, UUID entityId);

    boolean existsByReporterIdAndReportedEntityTypeAndReportedEntityId(
            UUID reporterId, ReportEntityType entityType, UUID entityId);

    List<Report> findByStatusOrderByPriorityDescCreatedAtAsc(ReportStatus status);

    List<Report> findByStatusInOrderByPriorityDescCreatedAtAsc(List<ReportStatus> statuses);
}
