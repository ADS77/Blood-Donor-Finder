package com.bd.blooddonorfinder.modules.trust.domain.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.util.Collection;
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

    /** Not decided yet, longest waiting first. */
    @Query("""
           SELECT r FROM Report r JOIN FETCH r.reporter LEFT JOIN FETCH r.reportedUser
           WHERE r.reviewedAt IS NULL
           ORDER BY r.createdAt
           """)
    List<Report> findOpen(Pageable pageable);

    /** One id for every report about one of these people. */
    @Query("SELECT r.reportedUser.id FROM Report r WHERE r.reportedUser.id IN :userIds")
    List<UUID> findReportedUserIds(@Param("userIds") Collection<UUID> userIds);

    List<Report> findByStatus(ReportStatus status);

    List<Report> findByReportedEntityTypeAndReportedEntityId(ReportEntityType entityType, UUID entityId);

    boolean existsByReporterIdAndReportedEntityTypeAndReportedEntityId(
            UUID reporterId, ReportEntityType entityType, UUID entityId);

    List<Report> findByStatusOrderByPriorityDescCreatedAtAsc(ReportStatus status);
}
