package com.bd.blooddonorfinder.modules.chat.domain.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.util.Collection;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.model.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ChatReportRepository extends JpaRepository<ChatReport, UUID> {

    List<ChatReport> findByReporterIdOrderByCreatedAtDesc(UUID reporterId);

    List<ChatReport> findByReportedUserIdOrderByCreatedAtDesc(UUID reportedUserId);

    /** Not decided yet, longest waiting first. */
    @Query("""
           SELECT r FROM ChatReport r JOIN FETCH r.reporter LEFT JOIN FETCH r.reportedUser
           WHERE r.resolvedAt IS NULL
           ORDER BY r.createdAt
           """)
    List<ChatReport> findOpen(Pageable pageable);

    /** One id for every report about one of these people. */
    @Query("SELECT r.reportedUser.id FROM ChatReport r WHERE r.reportedUser.id IN :userIds")
    List<UUID> findReportedUserIds(@Param("userIds") Collection<UUID> userIds);

    List<ChatReport> findByStatusOrderByCreatedAtDesc(ReportStatus status);

    @Query("SELECT COUNT(r) FROM ChatReport r WHERE r.reportedUser.id = :userId AND r.status = 'RESOLVED'")
    long countResolvedReportsByUser(UUID userId);

    boolean existsByChatIdAndReporterId(UUID chatId, UUID reporterId);
}
